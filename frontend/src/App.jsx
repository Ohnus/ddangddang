import { Route, Routes } from "react-router-dom";
import Header from "./components/Header";
import AuctionCreatePage from "./pages/AuctionCreatePage";
import AuctionDetailPage from "./pages/AuctionDetailPage";
import HomePage from "./pages/HomePage";
import LoginPage from "./pages/LoginPage";
import SignupPage from "./pages/SignupPage";

function App() {
  return (
    <>
      <Header />
      <main>
        <Routes>
          <Route path="/" element={<HomePage />} />
          <Route path="/auctions/new" element={<AuctionCreatePage />} />
          <Route path="/auctions/:id" element={<AuctionDetailPage />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/signup" element={<SignupPage />} />
        </Routes>
      </main>
    </>
  );
}

export default App;
