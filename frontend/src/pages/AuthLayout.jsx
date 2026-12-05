// Clock D: the clock face is cut out (evenodd) so it shows whatever background is behind it.
export const LogoMark = () => (
  <svg className="logo-mark" viewBox="2 2 96 96" fill="currentColor" aria-hidden="true">
    <path fillRule="evenodd" d="M18 5h24a45 45 0 0 1 0 90H18a6 6 0 0 1-6-6V11a6 6 0 0 1 6-6zM70 50a26 26 0 1 0-52 0a26 26 0 1 0 52 0z" />
    <path d="M44 50V32M44 50h13" fill="none" stroke="currentColor" strokeWidth="5" strokeLinecap="round" />
  </svg>
);

export const Logo = () => (
  <span className="logo"><LogoMark /><span className="logo-text">DineDash</span></span>
);

// Shared split-screen shell for the login and register pages.
export default function AuthLayout({ children }) {
  return (
    <div className="auth">
      <div className="auth-form">
        <Logo />
        {children}
      </div>
      <aside className="auth-hero">
        <h2>Food. Fast. Freedom.</h2>
        <p>A smarter way to use your campus canteen: order from any counter, pick a time slot, and collect when it's ready.</p>
        <div className="stats">
          <span>Order ahead</span>
          <span>Pick your slot</span>
          <span>Scan &amp; collect</span>
        </div>
      </aside>
    </div>
  );
}
