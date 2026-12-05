import { useEffect, useRef, useState } from 'react';

/** Opens the camera and calls onScan(text) once with the first QR code it reads. */
export default function QrScanner({ onScan, onClose }) {
  const id = useRef(`qr-${Math.random().toString(36).slice(2)}`).current;
  const [error, setError] = useState('');

  useEffect(() => {
    let scanner;
    let done = false;
    // Loaded on demand so the scanner library isn't in every page's bundle.
    import('html5-qrcode').then(({ Html5Qrcode }) => {
      if (done) return;
      scanner = new Html5Qrcode(id);
      scanner
        .start({ facingMode: 'environment' }, { fps: 10, qrbox: 220 }, (text) => {
          if (done) return;
          done = true;
          scanner.stop().catch(() => {}).finally(() => onScan(text.trim().toUpperCase()));
        })
        .catch((e) => setError(`Camera unavailable: ${e?.message ?? e}`));
    });
    return () => {
      done = true;
      if (scanner?.isScanning) scanner.stop().catch(() => {});
    };
  }, [id, onScan]);

  return (
    <div className="card scanner">
      <div className="row"><b>Scan the student's QR code</b><button type="button" className="ghost" onClick={onClose}>Close</button></div>
      <div id={id} className="scanner-view" />
      {error && <p className="error">{error}</p>}
    </div>
  );
}
