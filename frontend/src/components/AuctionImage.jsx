import { toApiUrl } from "../api/client";

function AuctionImage({ imageUrl, title }) {
  if (!imageUrl) {
    return <div className="auction-image auction-image-empty">사진 없음</div>;
  }
  return <img className="auction-image" src={toApiUrl(imageUrl)} alt={title} />;
}

export default AuctionImage;
