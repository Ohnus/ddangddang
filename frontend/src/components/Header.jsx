import { Link } from "react-router-dom";
import { useAuth } from "../hooks/useAuth";

const ROLE_LABEL = { BUYER: "구매자", SELLER: "판매자", ADMIN: "관리자" };

function Header() {
  const { member, logout } = useAuth();

  const handleLogout = async () => {
    try {
      await logout();
    } catch (error) {
      alert(error.message);
    }
  };

  return (
    <header className="header">
      <Link to="/" className="logo">
        땅땅
      </Link>
      <nav>
        {member ? (
          <>
            <span>
              {member.nickname} ({ROLE_LABEL[member.role]})
            </span>
            <button type="button" onClick={handleLogout}>
              로그아웃
            </button>
          </>
        ) : (
          <>
            <Link to="/login">로그인</Link>
            <Link to="/signup">회원가입</Link>
          </>
        )}
      </nav>
    </header>
  );
}

export default Header;
