import { toAssetUrl } from "../api/client";

function AuctionImage({ imageUrl, title }) {
  if (!imageUrl) return <div className="auction-image">사진 없음</div>;

  return <img className="auction-image" src={toAssetUrl(imageUrl)} alt={title} />;
}

export default AuctionImage;
