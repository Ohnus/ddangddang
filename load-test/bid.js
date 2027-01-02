// k6가 실행하는 입찰 시나리오. 직접 실행하지 않고 run.mjs가 값을 넣어 실행한다.
import http from "k6/http";
import { sleep } from "k6";
import exec from "k6/execution";
import { SharedArray } from "k6/data";
import { Counter, Trend } from "k6/metrics";

const { BASE, AUCTION, MODE, OUT } = __ENV;
const VUS = Number(__ENV.VUS);
const FROM = Number(__ENV.FROM); // 유지하기: 측정 시작 시각 / 한 번에 쏘기: 발사 시각
const TO = Number(__ENV.TO); // 유지하기: 측정 끝 시각
const START_PRICE = 1000;
const UNIT = 100;
const SUCCESS_RATIO = 0.1; // 유지하기에서 맞출 성공 비율. 거절은 저장하지 않아 빨리 끝나므로, 비율이 다르면 TPS를 비교할 수 없다.

// 모든 가상 유저가 토큰을 함께 쓴다. 한 명씩 복사하면 인원이 많을 때 k6의 메모리가 모자란다.
const tokens = new SharedArray("tokens", () => JSON.parse(open("./tokens.json")).buyers);

// 전체 구간의 건수. 성공 건수를 DB에 저장된 입찰 수와 비교한다.
const total = {
  accepted: new Counter("total_accepted"),
  rejected: new Counter("total_rejected"),
  ended: new Counter("total_ended"),
  error: new Counter("total_error"),
};
// 측정 구간의 응답시간. 건수도 여기서 센다.
const time = {
  all: new Trend("time_all", true),
  accepted: new Trend("time_accepted", true),
  rejected: new Trend("time_rejected", true),
  ended: new Trend("time_ended", true),
  error: new Trend("time_error", true),
};
const finishedAt = new Trend("finished_at", true); // 발사한 뒤 응답을 받을 때까지. 가장 큰 값이 모두 끝난 시간이다.
const late = new Counter("late"); // 발사 시각까지 준비하지 못한 가상 유저

const scenarios = {
  // 10초 동안 인원을 늘린 뒤 유지한다. 마감 시각이 지난 뒤에도 잠시 입찰해서 마감 처리와 겹치게 한다.
  hold: {
    exec: "hold",
    executor: "ramping-vus",
    startVUs: 0,
    stages: [
      { duration: "10s", target: VUS },
      { duration: `${Math.max(1, Math.ceil((TO + 5000 - Date.now()) / 1000) - 10)}s`, target: VUS },
    ],
    gracefulStop: "60s",
  },
  burst: { exec: "burst", executor: "per-vu-iterations", vus: VUS, iterations: 1, maxDuration: "5m" },
};

export const options = {
  scenarios: { [MODE]: scenarios[MODE] },
  summaryTrendStats: ["count", "med", "p(95)", "p(99)", "max"],
};

function bid(price) {
  const started = Date.now();
  const res = http.post(`${BASE}/auctions/${AUCTION}/bids`, JSON.stringify({ price }), {
    headers: { "Content-Type": "application/json", Authorization: `Bearer ${tokens[(exec.vu.idInTest - 1) % tokens.length]}` },
    timeout: "60s",
  });
  const now = Date.now();

  let kind = "error"; // 5xx, 시간 초과, 연결 실패
  if (res.status === 201) kind = "accepted";
  if (res.status === 409) kind = res.json("code") === "BID_PRICE_TOO_LOW" ? "rejected" : "ended";

  if (kind === "error") console.error(`입찰 오류: ${res.status} ${res.error}`); // run.mjs가 이유별로 모아서 보여 준다.

  total[kind].add(1);
  if (MODE === "burst" || (now >= FROM && now < TO)) {
    time.all.add(now - started);
    time[kind].add(now - started);
  }
  if (MODE === "burst") finishedAt.add(now - FROM);
  return kind;
}

// 가상 유저마다 따로 갖는 값
const offset = Math.random(); // 높은 금액을 내는 때가 한꺼번에 겹치지 않게 한다.
let tries = 0;
let wins = 0;

// 유지하기: 응답을 받으면 바로 다시 입찰한다.
// 내 성공 비율이 목표보다 낮으면 계속 오르는 금액으로 최고가를 노리고, 아니면 거절될 시작가를 낸다.
// 높은 금액도 나중에 보낸 더 높은 금액이 먼저 처리되면 거절되므로, 보낸 비율이 아니라 실제 성공 비율을 보고 정한다.
export function hold() {
  const aim = wins + offset < SUCCESS_RATIO * (tries + 1);
  const kind = bid(aim ? START_PRICE + UNIT * (exec.scenario.iterationInTest + 1) : START_PRICE);
  tries++;
  if (kind === "accepted") wins++;
}

// 한 번에 쏘기: 상세 화면을 보며 기다리다가(연결을 미리 열어 둠) 같은 시각에 한 번씩 입찰한다.
export function burst() {
  sleep(Math.random() * 10);
  http.get(`${BASE}/auctions/${AUCTION}`, { timeout: "60s" });

  const wait = FROM - Date.now();
  if (wait > 0) sleep(wait / 1000);
  else late.add(1);
  bid(START_PRICE + UNIT * Math.ceil(Math.random() * VUS));
}

export function handleSummary(data) {
  return { [OUT]: JSON.stringify(data.metrics) };
}
