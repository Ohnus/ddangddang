import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { createAuction } from "../api/auctions";
import { useAuth } from "../hooks/useAuth";

const MAX_IMAGE_SIZE = 5 * 1024 * 1024;

const INITIAL_FORM = {
  title: "",
  description: "",
  startPrice: "",
  minBidUnit: "",
  startAt: "",
  endAt: "",
};

function AuctionCreatePage() {
  const nav = useNavigate();
  const { member, authFetch } = useAuth();
  const [form, setForm] = useState(INITIAL_FORM);
  const [image, setImage] = useState(null);
  const [error, setError] = useState("");
  const [submitting, setSubmitting] = useState(false);

  // 화면 안내일 뿐이고, 실제 권한은 서버가 확인한다.
  if (member?.role !== "SELLER") {
    return (
      <p className="empty">판매자로 로그인하면 경매를 등록할 수 있습니다.</p>
    );
  }

  const handleChange = (e) =>
    setForm({ ...form, [e.target.name]: e.target.value });

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (image && image.size > MAX_IMAGE_SIZE) {
      setError("사진은 5MB 이하만 올릴 수 있습니다.");
      return;
    }
    setError("");
    setSubmitting(true);

    try {
      const { id } = await createAuction(authFetch, form, image);
      nav(`/auctions/${id}`);
    } catch (err) {
      setError(err.errors?.[0]?.reason ?? err.message);
      setSubmitting(false);
    }
  };

  return (
    <section className="form-page form-page-wide">
      <h1>경매 등록</h1>
      <form onSubmit={handleSubmit}>
        <label>
          물건 이름
          <input
            type="text"
            name="title"
            value={form.title}
            onChange={handleChange}
            maxLength={100}
            required
          />
        </label>
        <label>
          물건 설명
          <textarea
            name="description"
            value={form.description}
            onChange={handleChange}
            rows={5}
            maxLength={2000}
            required
          />
        </label>
        <label>
          사진 (선택, JPG·PNG·WebP 5MB 이하)
          <input
            type="file"
            accept="image/jpeg,image/png,image/webp"
            onChange={(e) => setImage(e.target.files[0] ?? null)}
          />
        </label>
        <div className="form-columns">
          <label>
            시작가 (원)
            <input
              type="number"
              name="startPrice"
              value={form.startPrice}
              onChange={handleChange}
              min={1}
              max={1000000000}
              required
            />
          </label>
          <label>
            최소 입찰 단위 (원)
            <input
              type="number"
              name="minBidUnit"
              value={form.minBidUnit}
              onChange={handleChange}
              min={1}
              max={1000000000}
              required
            />
          </label>
        </div>
        <div className="form-columns">
          <label>
            시작 시각 (비우면 바로 시작)
            <input
              type="datetime-local"
              name="startAt"
              value={form.startAt}
              onChange={handleChange}
            />
          </label>
          <label>
            마감 시각
            <input
              type="datetime-local"
              name="endAt"
              value={form.endAt}
              onChange={handleChange}
              required
            />
          </label>
        </div>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        <button
          type="submit"
          className="button button-primary"
          disabled={submitting}>
          등록하기
        </button>
      </form>
    </section>
  );
}

export default AuctionCreatePage;
