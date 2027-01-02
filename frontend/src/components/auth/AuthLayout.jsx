import { Outlet } from 'react-router-dom';
import { BORDER_RADIUS, COLORS } from '../../constants/design';

const AuthLayout = () => (
  <div style={{
    minHeight: '100vh', display: 'flex', alignItems: 'center', justifyContent: 'center',
    background: COLORS.background.secondary,
  }}>
    <div style={{ width: '100%', maxWidth: '440px', padding: '24px' }}>
      {/* Card */}
      <div style={{
        background: COLORS.background.primary, borderRadius: BORDER_RADIUS.lg,
        border: `1px solid ${COLORS.border.light}`, padding: '32px',
      }}>
        <Outlet />
      </div>

      {/* Footer */}
      <p style={{ textAlign: 'center', fontSize: '12px', color: COLORS.text.tertiary, marginTop: '24px',}}> Database migration, simplified.</p>
    </div>
  </div>
);

export default AuthLayout;