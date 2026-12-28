import { useEffect, useState } from "react";

// 일정 간격으로 바뀌는 현재 시각(ms). 남은 시간을 다시 그리는 데 쓴다.
export function useNow(intervalMs) {
  const [now, setNow] = useState(() => Date.now());

  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), intervalMs);
    return () => clearInterval(timer);
  }, [intervalMs]);

  return now;
}
