import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { existsEmail, signup } from "../api/members";

const INITIAL_FORM = {
  email: "",
  password: "",
  nickname: "",
  role: "BUYER",
};

function SignupPage() {
  const nav = useNavigate();
  const [form, setForm] = useState(INITIAL_FORM);
  // 중복으로 확인된 이메일. 입력값이 바뀌면 저절로 해당되지 않게 된다.
  const [takenEmail, setTakenEmail] = useState(null);
  const [error, setError] = useState("");
  const [submitting, setSubmitting] = useState(false);

  const isEmailTaken = form.email !== "" && form.email === takenEmail;

  const handleChange = (e) =>
    setForm({ ...form, [e.target.name]: e.target.value });

  // 입력이 300ms 멈추면 이메일 중복을 확인한다. 응답이 늦게 와도 이전 입력의 결과는 무시한다.
  useEffect(() => {
    if (!form.email.includes("@")) return;

    let ignore = false;
    const timer = setTimeout(async () => {
      try {
        const exists = await existsEmail(form.email);
        if (!ignore && exists) setTakenEmail(form.email);
      } catch {
        // 입력 중인 이메일의 형식 오류 등은 가입 버튼을 눌렀을 때 서버가 다시 알려준다.
      }
    }, 300);

    return () => {
      ignore = true;
      clearTimeout(timer);
    };
  }, [form.email]);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError("");
    setSubmitting(true);

    try {
      await signup(form);
      nav("/login");
    } catch (err) {
      setError(err.errors?.[0]?.reason ?? err.message);
      setSubmitting(false);
    }
  };

  return (
    <section className="form-page">
      <h1>회원가입</h1>
      <form onSubmit={handleSubmit}>
        <label>
          이메일
          <input
            type="email"
            name="email"
            value={form.email}
            onChange={handleChange}
            autoComplete="email"
            maxLength={30}
            required
          />
        </label>
        {isEmailTaken && (
          <p className="error">이미 사용 중인 이메일입니다.</p>
        )}
        <label>
          비밀번호 (8~20자)
          <input
            type="password"
            name="password"
            value={form.password}
            onChange={handleChange}
            autoComplete="new-password"
            minLength={8}
            maxLength={20}
            required
          />
        </label>
        <label>
          닉네임 (2~10자)
          <input
            type="text"
            name="nickname"
            value={form.nickname}
            onChange={handleChange}
            minLength={2}
            maxLength={10}
            required
          />
        </label>
        <label>
          회원 유형
          <select name="role" value={form.role} onChange={handleChange}>
            <option value="BUYER">구매자</option>
            <option value="SELLER">판매자</option>
          </select>
        </label>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        <button
          type="submit"
          className="button button-primary"
          disabled={submitting || isEmailTaken}>
          가입하기
        </button>
      </form>
      <p className="muted">
        이미 계정이 있나요? <Link to="/login">로그인</Link>
      </p>
    </section>
  );
}

export default SignupPage;
