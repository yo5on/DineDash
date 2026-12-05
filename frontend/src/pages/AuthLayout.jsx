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
        <h2>Skip the canteen queue.</h2>
        <p>Order from any counter, pick a time slot, and collect your food when it's ready.</p>
        <div className="stats">
          <span>Order ahead</span>
          <span>Pick your slot</span>
          <span>Scan &amp; collect</span>
        </div>
      </aside>
    </div>
  );
}
