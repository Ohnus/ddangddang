import { STATUS_LABEL } from "../utils/auction";

function StatusBadge({ status }) {
  return (
    <span className={`badge badge-${status.toLowerCase()}`}>
      {STATUS_LABEL[status]}
    </span>
  );
}

export default StatusBadge;
