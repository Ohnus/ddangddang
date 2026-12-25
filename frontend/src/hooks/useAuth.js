import { useContext } from "react";
import { AuthContext } from "../auth/AuthContext";

// { member, login, logout, authFetch } — member가 null이면 비로그인 상태
export function useAuth() {
  return useContext(AuthContext);
}
