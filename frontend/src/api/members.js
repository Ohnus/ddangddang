import { request } from "./client";

export const signup = (form) =>
  request("/api/v1/members/signup", { method: "POST", body: form });

export const existsEmail = (email) =>
  request(
    `/api/v1/members/email/exists?email=${encodeURIComponent(email)}`
  );
