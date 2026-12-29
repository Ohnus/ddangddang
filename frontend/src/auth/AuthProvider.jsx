import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import * as authApi from "../api/auth";
import { request } from "../api/client";
import { AuthContext } from "./AuthContext";

const MY_INFO_PATH = "/api/v1/members/me";
const RESTORE_WAIT_MS = 3000;

// Access Token은 메모리에만 둔다. 새로고침하면 사라지므로 처음 열 때 Refresh Token 쿠키로 다시 받는다.
export function AuthProvider({ children }) {
  const accessTokenRef = useRef(null);
  const [member, setMember] = useState(null);
  const [loading, setLoading] = useState(true);

  // 로그인이 필요한 요청. 401이면 토큰을 재발급받아 한 번만 다시 보낸다.
  const authFetch = useCallback(async (path, options) => {
    const send = () =>
      request(path, { ...options, accessToken: accessTokenRef.current });

    try {
      return await send();
    } catch (error) {
      if (error.status !== 401) throw error;
    }

    try {
      const { accessToken } = await authApi.reissue();
      accessTokenRef.current = accessToken;
    } catch (error) {
      // 서버에 잠시 연결되지 않은 것만으로 로그아웃시키지 않는다.
      if (error.status === 401) {
        accessTokenRef.current = null;
        setMember(null);
      }
      throw error;
    }

    return send();
  }, []);

  const login = useCallback(
    async (email, password) => {
      const { accessToken } = await authApi.login(email, password);
      accessTokenRef.current = accessToken;
      setMember(await authFetch(MY_INFO_PATH));
    },
    [authFetch]
  );

  const logout = useCallback(async () => {
    await authApi.logout();
    accessTokenRef.current = null;
    setMember(null);
  }, []);

  // 첫 접근: Refresh Token 쿠키로 로그인을 복구한다. 쿠키가 없거나 만료됐으면 비로그인 상태로 시작한다.
  // 서버가 꺼져 있어도 화면은 열리도록 기다리는 시간만 제한한다. 재발급을 취소하면 새 쿠키를 놓쳐 로그인이 풀릴 수 있다.
  useEffect(() => {
    const timer = setTimeout(() => setLoading(false), RESTORE_WAIT_MS);

    authApi
      .reissue()
      .then(({ accessToken }) => {
        accessTokenRef.current = accessToken;
        return authFetch(MY_INFO_PATH);
      })
      .then(setMember)
      .catch(() => {})
      .finally(() => setLoading(false));

    return () => clearTimeout(timer);
  }, [authFetch]);

  const value = useMemo(
    () => ({ member, login, logout, authFetch }),
    [member, login, logout, authFetch]
  );

  return (
    <AuthContext.Provider value={value}>
      {loading ? <p className="empty">불러오는 중...</p> : children}
    </AuthContext.Provider>
  );
}
