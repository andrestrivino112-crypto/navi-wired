import { useEffect, useState } from 'react';
import { initials } from '../utils/format';
export default function Avatar({ alias, src, size = 'md' }) {
  const [failed, setFailed] = useState(false);
  useEffect(() => setFailed(false), [src]);
  return (
    <span className={`avatar avatar-${size}`} aria-hidden="true">
      {src && !failed ? (
        <img src={src} alt="" loading="lazy" onError={() => setFailed(true)} />
      ) : (
        initials(alias)
      )}
    </span>
  );
}
