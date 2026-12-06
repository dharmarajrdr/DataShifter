
export const LogoIcon = () => (
  <div style={{
    width: 28, height: 28, borderRadius: 6, background: '#534AB7',
    display: 'flex', alignItems: 'center', justifyContent: 'center',
  }}>
    <svg width="16" height="16" viewBox="0 0 16 16" fill="none">
      <path d="M2 8h4l2-4 2 8 2-4h2" stroke="#fff" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  </div>
);

export const PipelineIcon = ({ color = '#6B6B6B', size = 16 }) => (
  <svg width={size} height={size} viewBox="0 0 16 16" fill="none">
    <rect x="1" y="1" width="6" height="6" rx="1.5" stroke={color} strokeWidth="1.3" />
    <rect x="9" y="1" width="6" height="6" rx="1.5" stroke={color} strokeWidth="1.3" />
    <rect x="1" y="9" width="6" height="6" rx="1.5" stroke={color} strokeWidth="1.3" />
    <rect x="9" y="9" width="6" height="6" rx="1.5" stroke={color} strokeWidth="1.3" />
  </svg>
);

export const WorkflowIcon = ({ color = '#6B6B6B', size = 16 }) => (
  <svg width={size} height={size} viewBox="0 0 16 16" fill="none">
    <rect x="2" y="1.5" width="4.5" height="4" rx="1" stroke={color} strokeWidth="1.3" />
    <rect x="9.5" y="6" width="4.5" height="4" rx="1" stroke={color} strokeWidth="1.3" />
    <rect x="2" y="10.5" width="4.5" height="4" rx="1" stroke={color} strokeWidth="1.3" />
    <path d="M6.5 3.5H8a1.5 1.5 0 011.5 1.5v3h0M9.5 8H8a1.5 1.5 0 00-1.5 1.5v3" stroke={color} strokeWidth="1.3" strokeLinecap="round" />
  </svg>
);

export const ConnectionIcon = ({ color = '#6B6B6B', size = 16 }) => (
  <svg width={size} height={size} viewBox="0 0 16 16" fill="none">
    <ellipse cx="8" cy="4.5" rx="5.5" ry="2.5" stroke={color} strokeWidth="1.3" />
    <path d="M2.5 4.5v7c0 1.38 2.46 2.5 5.5 2.5s5.5-1.12 5.5-2.5v-7" stroke={color} strokeWidth="1.3" />
    <path d="M2.5 8c0 1.38 2.46 2.5 5.5 2.5s5.5-1.12 5.5-2.5" stroke={color} strokeWidth="1.3" />
  </svg>
);

export const MonitorIcon = ({ color = '#6B6B6B', size = 16 }) => (
  <svg width={size} height={size} viewBox="0 0 16 16" fill="none">
    <rect x="1.5" y="2" width="13" height="9" rx="1.5" stroke={color} strokeWidth="1.3" />
    <path d="M5 14h6M8 11v3" stroke={color} strokeWidth="1.3" strokeLinecap="round" />
  </svg>
);

export const SettingsIcon = ({ color = '#6B6B6B', size = 16 }) => (
  <svg width={size} height={size} viewBox="0 0 16 16" fill="none">
    <circle cx="8" cy="8" r="2" stroke={color} strokeWidth="1.3" />
    <path d="M8 1v2M8 13v2M1 8h2M13 8h2M3.05 3.05l1.41 1.41M11.54 11.54l1.41 1.41M3.05 12.95l1.41-1.41M11.54 4.46l1.41-1.41" stroke={color} strokeWidth="1.3" strokeLinecap="round" />
  </svg>
);

export const InfoIcon = ({ color = '#185FA5', size = 14 }) => (
  <svg width={size} height={size} viewBox="0 0 14 14" fill="none">
    <circle cx="7" cy="7" r="6" stroke={color} strokeWidth="1.2" fill="none" />
    <path d="M7 5.5v3M7 10.5h0.01" stroke={color} strokeWidth="1.2" strokeLinecap="round" />
  </svg>
);

export const DragIcon = () => (
  <svg width="12" height="12" viewBox="0 0 12 12" fill="none">
    <circle cx="4" cy="3" r="1" fill="#9B9B9B" /><circle cx="8" cy="3" r="1" fill="#9B9B9B" />
    <circle cx="4" cy="6" r="1" fill="#9B9B9B" /><circle cx="8" cy="6" r="1" fill="#9B9B9B" />
    <circle cx="4" cy="9" r="1" fill="#9B9B9B" /><circle cx="8" cy="9" r="1" fill="#9B9B9B" />
  </svg>
);

export const CloseIcon = ({ color = '#6B6B6B', size = 14 }) => (
  <svg width={size} height={size} viewBox="0 0 14 14" fill="none">
    <path d="M3 3l8 8M11 3l-8 8" stroke={color} strokeWidth="1.5" strokeLinecap="round" />
  </svg>
);

export const WarningIcon = ({ color = '#854F0B', size = 14 }) => (
  <svg width={size} height={size} viewBox="0 0 14 14" fill="none">
    <path d="M7 1L1 13h12L7 1z" stroke={color} strokeWidth="1.2" fill="none" />
    <path d="M7 5.5v3" stroke={color} strokeWidth="1.3" strokeLinecap="round" />
    <circle cx="7" cy="10.5" r="0.6" fill={color} />
  </svg>
);

export const SpannerIcon = ({ size = 18 }) => (
  <svg width={size} height={size} viewBox="0 0 18 18" fill="none">
    <path d="M9 2L3 6v6l6 4 6-4V6L9 2z" stroke="#185FA5" strokeWidth="1.2" fill="none" />
    <path d="M9 10V6M6 8l3 2 3-2" stroke="#185FA5" strokeWidth="1.2" strokeLinecap="round" />
  </svg>
);

export const OracleIcon = ({ size = 18 }) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="none" aria-hidden="true">
    <rect x="2" y="6.5" width="20" height="11" rx="5.5" stroke="#C74634" strokeWidth="3.2" fill="none" />
  </svg>
);

export const PostgresIcon = ({ size = 18 }) => (
  <svg width={size} height={size} viewBox="0 0 24 24" fill="none" aria-hidden="true">
    <path
      d="M17.2 4.2c-1.5-.9-3.4-.8-5.2-.2-1.8-.6-3.7-.7-5.2.2C4.5 5.6 3.5 8.5 4.3 11.4c.5 1.8 1.7 3.2 3.1 4.1.2 1.4.7 2.8 1.5 3.8.6.7 1.4 1.1 2.2 1.1.8 0 1.4-.4 1.8-1 .3-.5.4-1.2.4-1.9v-2.2c.6.1 1.2.1 1.8 0v2.1c0 .9.2 1.7.7 2.2.5.6 1.2.9 1.9.8.9-.1 1.7-.8 2.1-1.9.3-.8.3-1.8-.1-2.7.9-1.1 1.5-2.5 1.7-4.1.4-2.9-.8-6.1-4.2-7.5z"
      fill="#336791"
    />
    <circle cx="9.2" cy="9.2" r="1.1" fill="#FFFFFF" />
    <circle cx="14.8" cy="9.2" r="1.1" fill="#FFFFFF" />
    <path d="M12 11.2v4.8" stroke="#FFFFFF" strokeWidth="1.3" strokeLinecap="round" />
  </svg>
);

export const ProfileIcon = ({ color = '#6B6B6B', size = 16 }) => (
  <svg width={size} height={size} viewBox="0 0 16 16" fill="none">
    <circle cx="8" cy="5.5" r="3" stroke={color} strokeWidth="1.3" />
    <path d="M2.5 14c0-2.76 2.46-5 5.5-5s5.5 2.24 5.5 5" stroke={color} strokeWidth="1.3" strokeLinecap="round" />
  </svg>
);

export const UploadIcon = ({ color = '#6B6B6B', size = 16 }) => (
  <svg width={size} height={size} viewBox="0 0 16 16" fill="none">
    <path d="M8 1v9M8 1l-3 3M8 1l3 3" stroke={color} strokeWidth="1.3" strokeLinecap="round" />
    <path d="M2.5 12.5h11c0.83 0 1.5-0.67 1.5-1.5v-2c0-0.83-0.67-1.5-1.5-1.5h-11c-0.83 0-1.5 0.67-1.5 1.5v2c0 0.83 0.67 1.5 1.5 1.5z" stroke={color} strokeWidth="1.3" />
  </svg>
);

export const BeetelIcon = ({ color = '#6B6B6B', size = 16 }) => (
  <svg width={size} height={size} viewBox="0 0 16 16" fill="none">
    <path d="M8 1.5L9.4 5.2L13.1 6.6L9.4 8L8 11.7L6.6 8L2.9 6.6L6.6 5.2L8 1.5Z" stroke={color} strokeWidth="1.3" strokeLinejoin="round" />
    <path d="M12.5 10.5L13.1 12.1L14.7 12.7L13.1 13.3L12.5 14.9L11.9 13.3L10.3 12.7L11.9 12.1L12.5 10.5Z" stroke={color} strokeWidth="1.1" strokeLinejoin="round" />
  </svg>
);

export const NotifyHubIcon = ({ color = '#6B6B6B', size = 16 }) => (
  <svg width={size} height={size} viewBox="0 0 16 16" fill="none">
    <path d="M8 1.5a4.5 4.5 0 00-4.5 4.5v3.25L2 11.5v1h12v-1l-1.5-2.25V6a4.5 4.5 0 00-4.5-4.5zM6.5 13.5a1.5 1.5 0 003 0" stroke={color} strokeWidth="1.3" strokeLinecap="round" strokeLinejoin="round" />
  </svg>
);