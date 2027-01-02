// 부하 테스트 실행기. 경매를 만들고, 실시간 화면을 연결하고, k6를 실행하고, 결과를 표와 CSV로 남긴다.
//   node load-test/run.mjs hold              50 → 100 → 200 → 400 → 800명. 합격 기준을 넘으면 멈춘다.
//   node load-test/run.mjs hold 100 200      인원을 직접 정한다.
//   node load-test/run.mjs burst 1000        1,000명이 동시에 한 번씩 입찰한다.
import { execFileSync, spawn } from "node:child_process";
import { appendFileSync, existsSync, mkdirSync, mkdtempSync, readFileSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { setTimeout as sleep } from "node:timers/promises";

const BASE = process.env.BASE_URL ?? "https://api.ddangddang.shop/api/v1";
const STRATEGY = process.env.STRATEGY ?? "pessimistic"; // 결과에 적을 이름. 실제 방식은 서버의 BID_STRATEGY가 정한다.
const HOLD_SECONDS = Number(process.env.HOLD_SECONDS ?? 60);
const WARMUP = process.env.WARMUP !== "0";
const VIEWERS = Number(process.env.VIEWERS ?? 100); // 실시간 화면(SSE) 수
const LIMIT = { p95: 500, p99: 1000 }; // 유지하기의 합격 기준 (ms)
const SUCCESS_PERCENT = { min: 8, max: 12 }; // 유지하기의 성공 비율(목표 10%)이 이 범위를 벗어나면 알려 준다.

const DIR = import.meta.dirname;
const TOKENS = join(DIR, "tokens.json");
const CSV = join(DIR, "results", "results.csv");

const [mode, ...counts] = process.argv.slice(2);
if (!["hold", "burst"].includes(mode) || (mode === "burst" && counts.length === 0)) {
  console.log("사용법: node load-test/run.mjs hold [인원...] | burst 인원...");
  process.exit(1);
}
const stages = counts.length ? counts.map(Number) : [50, 100, 200, 400, 800];

// 오류가 나면 긴 내용 대신 이유만 보여 준다.
process.on("uncaughtException", (error) => {
  console.error(`\n중단: ${error.message}`);
  setTimeout(() => process.exit(1), 500); // 바로 끄면 윈도우에서 연결을 정리하다가 오류가 난다.
});

// ---- 준비 ----

function checkK6() {
  try {
    execFileSync("k6", ["version"], { stdio: "ignore" });
  } catch {
    throw new Error("k6를 찾지 못했습니다. winget install GrafanaLabs.k6 를 실행하고 터미널을 다시 여세요.");
  }
}

async function login(i) {
  const res = await fetch(`${BASE}/auth/login`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ email: `load${i}@example.com`, password: "password12" }),
  });
  if (!res.ok) throw new Error("시험 계정으로 로그인하지 못했습니다. 서버에서 load-test/server.sh on을 실행했는지 확인하세요.");
  return (await res.json()).data.accessToken;
}

// 로그인은 느리므로(BCrypt) 미리 해 두고, 남은 시간이 1시간 넘으면 다시 쓴다.
async function prepareTokens() {
  if (existsSync(TOKENS)) {
    const saved = JSON.parse(readFileSync(TOKENS, "utf8"));
    const { exp } = JSON.parse(Buffer.from(saved.seller.split(".")[1], "base64url"));
    if (saved.base === BASE && exp * 1000 > Date.now() + 3600_000) return saved;
  }
  console.log("시험 계정 500명 로그인 중...");
  const seller = await login(501);
  const buyers = [];
  for (let i = 1; i <= 500; i += 10) {
    buyers.push(...(await Promise.all(Array.from({ length: 10 }, (_, k) => login(i + k)))));
  }
  const saved = { base: BASE, seller, buyers };
  writeFileSync(TOKENS, JSON.stringify(saved));
  return saved;
}

async function createAuction(seller, title, endAt) {
  const form = new FormData();
  const korean = new Date(Math.ceil(endAt / 1000) * 1000 + 9 * 3600_000).toISOString().slice(0, 19);
  Object.entries({ title, description: "부하 테스트", startPrice: 1000, minBidUnit: 100, endAt: korean })
    .forEach(([key, value]) => form.append(key, value));
  const res = await fetch(`${BASE}/auctions`, { method: "POST", headers: { Authorization: `Bearer ${seller}` }, body: form });
  if (!res.ok) throw new Error(`경매를 만들지 못했습니다(${res.status}). 서버가 측정 모드인지 확인하세요. 토큰 문제면 load-test/tokens.json을 지우고 다시 실행하세요.`);
  return (await res.json()).data.id;
}

const auction = async (id) => (await (await fetch(`${BASE}/auctions/${id}`)).json()).data;

// 백엔드까지 가지 않는 주소를 불러 네트워크 왕복 시간만 잰다. PC에서 재므로 날마다 다를 수 있어 함께 기록한다.
async function roundTrip() {
  const url = new URL("/", BASE);
  const times = [];
  for (let i = 0; i < 11; i++) {
    const started = performance.now();
    await (await fetch(url)).text();
    times.push(performance.now() - started);
  }
  return Math.round(times.slice(1).sort((a, b) => a - b)[5]); // 첫 번째는 연결하는 시간이 섞여 뺀다.
}

// 실시간 화면을 보는 사람들. 마지막으로 받은 상태를 기억한다.
function openViewers(id) {
  const stop = new AbortController();
  const viewers = Array.from({ length: VIEWERS }, () => ({ last: null, events: 0 }));
  viewers.forEach(async (viewer) => {
    try {
      const res = await fetch(`${BASE}/auctions/${id}/stream`, { signal: stop.signal });
      let rest = "";
      for await (const chunk of res.body.pipeThrough(new TextDecoderStream())) {
        const lines = (rest + chunk).split("\n");
        rest = lines.pop();
        for (const line of lines.filter((l) => l.startsWith("data:"))) {
          viewer.last = JSON.parse(line.slice(5));
          viewer.events++;
        }
      }
    } catch {
      // 측정이 끝나 연결을 끊었거나 서버가 끊은 경우. 받은 내용은 아래에서 비교한다.
    }
  });
  return { viewers, close: () => stop.abort() };
}

// ---- 실행 ----

// 시스템 오류를 이유별로 센다. 상태 코드 0은 응답을 받지 못했다는 뜻이다.
function printErrors(log) {
  const reasons = {};
  for (const [, reason] of log.matchAll(/입찰 오류: (.*?)" source=console/g)) {
    const key = reason.replace(/\d+\.\d+\.\d+\.\d+:\d+/g, "(주소)"); // 요청마다 포트가 달라 그대로 두면 모이지 않는다.
    reasons[key] = (reasons[key] ?? 0) + 1;
  }
  Object.entries(reasons).forEach(([reason, count]) => console.log(`  시스템 오류의 이유: ${reason} → ${count}건`));
}

function runK6(env) {
  const out = join(mkdtempSync(join(tmpdir(), "k6-")), "summary.json");
  const args = Object.entries({ ...env, BASE, OUT: out }).flatMap(([key, value]) => ["-e", `${key}=${value}`]);
  return new Promise((resolve, reject) => {
    const k6 = spawn("k6", ["run", "--quiet", ...args, join(DIR, "bid.js")], { stdio: ["ignore", "ignore", "pipe"] });
    let errors = "";
    k6.stderr.on("data", (chunk) => (errors += chunk));
    k6.on("error", reject);
    k6.on("close", () => {
      if (!existsSync(out)) return reject(new Error(`k6가 결과를 남기지 못했습니다.\n${errors.slice(-2000)}`));
      printErrors(errors);
      const metrics = JSON.parse(readFileSync(out, "utf8"));
      resolve((name, stat) => metrics[name]?.values[stat] ?? 0);
    });
  });
}

async function measure(tokens, vus, seconds, title) {
  const from = Date.now() + 20_000 + vus * 10; // k6가 준비하고 인원을 늘릴 시간
  const to = from + seconds * 1000;
  // 유지하기는 측정이 끝나고 3초 뒤에 마감해서, 입찰이 몰리는 중에 마감되는 상황도 함께 만든다.
  const id = await createAuction(tokens.seller, title, mode === "hold" ? to + 3000 : from + 300_000);
  const { viewers, close } = openViewers(id);
  const get = await runK6({ MODE: mode, AUCTION: id, VUS: vus, FROM: from, TO: to });

  let state = await auction(id);
  for (let i = 0; i < 10 && mode === "hold" && state.status === "ONGOING"; i++) {
    await sleep(1000);
    state = await auction(id);
  }
  await sleep(1000); // 마지막 상태가 화면에 도착할 시간
  close();

  const count = (kind) => get(`time_${kind}`, "count");
  const elapsed = mode === "hold" ? seconds : get("finished_at", "max") / 1000;
  return {
    auction: id,
    tps: count("all") / elapsed,
    acceptedTps: count("accepted") / elapsed,
    p50: get("time_all", "med"),
    p95: get("time_all", "p(95)"),
    p99: get("time_all", "p(99)"),
    max: get("time_all", "max"),
    acceptedP95: get("time_accepted", "p(95)"),
    rejectedP95: get("time_rejected", "p(95)"),
    elapsed,
    count: count("all"),
    accepted: count("accepted"),
    rejected: count("rejected"),
    endedEarly: count("ended"),
    errors: get("total_error", "count"),
    late: get("late", "count"),
    allAccepted: get("total_accepted", "count"),
    saved: state.bidCount,
    status: state.status,
    events: Math.round(viewers.reduce((sum, v) => sum + v.events, 0) / VIEWERS || 0),
    synced: viewers.filter((v) => v.last?.bidSeq === state.bidCount && v.last?.status === state.status).length,
  };
}

function judge(r) {
  const problems = [];
  if (r.errors > 0) problems.push(`시스템 오류 ${r.errors}건`);
  if (r.allAccepted !== r.saved) problems.push(`성공 응답 ${r.allAccepted}건 ≠ 저장 ${r.saved}건`);
  if (mode === "hold" && r.status !== "SOLD") problems.push(`마감되지 않음(${r.status})`);
  if (mode === "hold" && r.p95 > LIMIT.p95) problems.push(`p95 ${LIMIT.p95}ms 초과`);
  if (mode === "hold" && r.p99 > LIMIT.p99) problems.push(`p99 ${LIMIT.p99}ms 초과`);
  return problems;
}

function save(vus, rtt, r, problems) {
  mkdirSync(join(DIR, "results"), { recursive: true });
  if (!existsSync(CSV)) {
    // 맨 앞의 \uFEFF는 엑셀에서 한글이 깨지지 않게 한다.
    writeFileSync(CSV, "\uFEFF측정 시각,커밋,방식,테스트,인원,측정 시간(초),TPS,성공 TPS,p50,p95,p99,최대,성공 p95,거절 p95,전체 건수,성공,거절,시스템 오류,성공 응답(전체),저장된 입찰,실시간 화면,최종 상태를 받은 화면,네트워크 왕복,경매 번호,판정\n");
  }
  const commit = execFileSync("git", ["rev-parse", "--short", "HEAD"], { cwd: DIR }).toString().trim();
  const ms = Math.round;
  appendFileSync(CSV, [
    new Date(Date.now() + 9 * 3600_000).toISOString().slice(0, 19).replace("T", " "), commit, STRATEGY, mode, vus,
    r.elapsed.toFixed(1), r.tps.toFixed(1), r.acceptedTps.toFixed(1), ms(r.p50), ms(r.p95), ms(r.p99), ms(r.max),
    ms(r.acceptedP95), ms(r.rejectedP95), r.count, r.accepted, r.rejected, r.errors, r.allAccepted, r.saved,
    VIEWERS, r.synced, rtt, r.auction, problems.join(" / ") || "합격",
  ].join(",") + "\n");
}

function print(vus, r, problems) {
  const ms = (value) => `${Math.round(value)}ms`;
  const percent = (r.accepted / r.count) * 100 || 0;
  console.log(`\n[${vus}명] ${problems.length ? "불합격: " + problems.join(", ") : "합격"}`);
  console.log(`  TPS ${r.tps.toFixed(1)} (성공 ${r.acceptedTps.toFixed(1)})   p50 ${ms(r.p50)}  p95 ${ms(r.p95)}  p99 ${ms(r.p99)}  최대 ${ms(r.max)}`);
  console.log(`  ${r.count}건: 성공 ${r.accepted}(${percent.toFixed(1)}%), 거절 ${r.rejected}, 시스템 오류 ${r.errors}   ${mode === "burst" ? `모두 끝나는 데 ${r.elapsed.toFixed(1)}초` : ""}`);
  console.log(`  성공 응답 ${r.allAccepted}건 = 저장된 입찰 ${r.saved}건 ${r.allAccepted === r.saved ? "일치" : "불일치"}   실시간 화면 ${r.synced}/${VIEWERS}개가 최종 상태를 받음 (평균 ${r.events}번 갱신)`);
  if (r.endedEarly > 0) console.log(`  주의: 측정 구간에 마감 거절이 ${r.endedEarly}건 있습니다. PC와 서버의 시계가 다른지 확인하세요.`);
  if (mode === "hold" && (percent < SUCCESS_PERCENT.min || percent > SUCCESS_PERCENT.max)) {
    console.log("  주의: 성공 비율이 목표(10%)에서 벗어났습니다. 다른 결과와 TPS를 바로 비교할 수 없습니다.");
  }
  if (r.late > 0) console.log(`  주의: ${r.late}명이 발사 시각까지 준비하지 못했습니다. PC나 네트워크가 부족할 수 있습니다.`);
}

checkK6();
const tokens = await prepareTokens();
const rtt = await roundTrip();
console.log(`대상 ${BASE}   네트워크 왕복 ${rtt}ms   실시간 화면 ${VIEWERS}개`);

if (WARMUP) {
  console.log("준비 운동 중... (기록하지 않음)");
  const id = await createAuction(tokens.seller, "[준비 운동]", Date.now() + 3600_000);
  await runK6({ MODE: "hold", AUCTION: id, VUS: 50, FROM: Date.now(), TO: Date.now() + 55_000 });
}

for (const vus of stages) {
  await sleep(5000);
  console.log(`\n${vus}명 측정 중... (약 ${mode === "hold" ? HOLD_SECONDS + 30 : 60}초)`);
  const result = await measure(tokens, vus, HOLD_SECONDS, `[측정] ${mode === "hold" ? "유지하기" : "한 번에 쏘기"} ${vus}명`);
  const problems = judge(result);
  print(vus, result, problems);
  save(vus, rtt, result, problems);
  if (problems.length && vus !== stages.at(-1)) {
    console.log("\n합격 기준을 넘어 멈춥니다. 바로 앞 단계의 TPS가 이번 측정의 한계입니다.");
    break;
  }
}
console.log(`\n결과를 ${CSV}에 저장했습니다. 서버에서 load-test/server.sh verify로 정합성을 검사하세요.`);
