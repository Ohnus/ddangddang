export const STATUS_LABEL = {
  SCHEDULED: "시작 전",
  ONGOING: "진행 중",
  SOLD: "낙찰",
  UNSOLD: "유찰",
  CANCELED: "중단",
};

export const formatPrice = (price) => `${price.toLocaleString("ko-KR")}원`;

// 서버는 시간대 없는 한국 시각("2027-01-01T12:00:00")을 준다. 변환하지 않고 그대로 보여준다.
export const formatDateTime = (dateTime) =>
  dateTime.slice(0, 16).replace("T", " ");
