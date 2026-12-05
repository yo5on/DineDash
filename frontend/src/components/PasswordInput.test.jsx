import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import PasswordInput from './PasswordInput.jsx';

describe('PasswordInput', () => {
  it('hides the password until the eye button is pressed, then hides it again', async () => {
    const u = userEvent.setup();
    render(<label>Password <PasswordInput defaultValue="secret123" /></label>);
    const input = screen.getByDisplayValue('secret123');
    expect(input).toHaveAttribute('type', 'password');

    await u.click(screen.getByRole('button', { name: 'Show password' }));
    expect(input).toHaveAttribute('type', 'text');

    await u.click(screen.getByRole('button', { name: 'Hide password' }));
    expect(input).toHaveAttribute('type', 'password');
  });

  it('does not submit the form when toggled', async () => {
    const u = userEvent.setup();
    let submitted = false;
    render(<form onSubmit={(e) => { e.preventDefault(); submitted = true; }}><PasswordInput /></form>);
    await u.click(screen.getByRole('button', { name: 'Show password' }));
    expect(submitted).toBe(false);
  });
});
