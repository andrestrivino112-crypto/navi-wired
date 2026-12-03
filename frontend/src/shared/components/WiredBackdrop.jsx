// Órbitas puramente decorativas: no interceptan clics ni anuncian contenido.
export default function WiredBackdrop() {
  return (
    <div className="wired-backdrop" aria-hidden="true">
      <i className="wired-orbit wired-orbit-outer" />
      <i className="wired-orbit wired-orbit-inner" />
      <i className="wired-horizon" />
      <i className="wired-beacon" />
    </div>
  );
}
