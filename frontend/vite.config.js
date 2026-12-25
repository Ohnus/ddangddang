import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  // 저장소 루트의 .env를 함께 쓴다. VITE_로 시작하는 값만 브라우저 코드에 들어간다.
  envDir: "..",
  // 백엔드 CORS 허용 주소와 같아야 하므로, 포트가 사용 중이면 다른 포트로 넘어가지 않고 실패하게 한다.
  server: { port: 5173, strictPort: true },
});
