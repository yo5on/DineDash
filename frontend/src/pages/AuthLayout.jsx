export const Logo = () => (
  <span className="logo"><span className="logo-mark" aria-hidden="true">D</span><span className="logo-text">DineDash</span></span>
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
