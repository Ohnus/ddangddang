export const STATUS_LABEL = {
  SCHEDULED: "시작 전",
  ONGOING: "진행 중",
  SOLD: "낙찰",
  UNSOLD: "유찰",
  CANCELED: "중단",
};

export const isFinished = (status) =>
  status === "SOLD" || status === "UNSOLD" || status === "CANCELED";

export const formatPrice = (price) => `${price.toLocaleString("ko-KR")}원`;

// 서버는 시간대 없는 한국 시각("2027-01-01T12:00:00")을 준다. 변환하지 않고 그대로 보여준다.
export const formatDateTime = (dateTime) =>
  dateTime.slice(0, 16).replace("T", " ");

// 남은 시간을 계산할 때만 한국 시각으로 해석해 밀리초로 바꾼다. 사용자 PC의 시간대와 상관없이 맞는다.
export const toTimestamp = (dateTime) =>
  Date.parse(`${dateTime.slice(0, 23)}+09:00`);

const pad = (number) => String(number).padStart(2, "0");

// 상세 화면용: "2일 03:04:05"
export function formatCountdown(ms) {
  const total = Math.max(0, Math.ceil(ms / 1000));
  const days = Math.floor(total / 86400);
  const time = [
    Math.floor((total % 86400) / 3600),
    Math.floor((total % 3600) / 60),
    total % 60,
  ]
    .map(pad)
    .join(":");
  return days > 0 ? `${days}일 ${time}` : time;
}

// 목록용: "3시간 뒤"처럼 대략적인 값
export function formatRoughTime(ms) {
  const minutes = Math.floor(ms / 60000);
  if (minutes < 1) return "곧";
  if (minutes < 60) return `${minutes}분 뒤`;
  if (minutes < 1440) return `${Math.floor(minutes / 60)}시간 뒤`;
  return `${Math.floor(minutes / 1440)}일 뒤`;
}
