import { Library, Server, ShoppingBag } from 'lucide-react';
import { useLocation, useNavigate } from 'react-router-dom';
import { BeetelIcon, ConnectionIcon, NotifyHubIcon, PipelineIcon, SettingsIcon, WorkflowIcon } from '../Icons';
import SidebarNavItem from './SidebarNavItem';

export const NAV_ITEMS = [
  { label: 'Pipelines', path: '/pipelines', icon: PipelineIcon },
  { label: 'Workflows', path: '/workflows', icon: WorkflowIcon },
  { label: 'Connections', path: '/connections', icon: ConnectionIcon },
  { label: 'Deployment Groups', path: '/deployment-groups', icon: Server },
  { label: 'Library', path: '/library/adapters', icon: Library },
  { label: 'Alerts', path: '/notifyhub/channels', icon: NotifyHubIcon },
  { label: 'Beetel AI', path: '/beetel', icon: BeetelIcon },
  { label: 'Marketplace', path: '/marketplace', icon: ShoppingBag },
  { label: 'Settings', path: '/settings/org', icon: SettingsIcon },
];

/**
 * Sidebar navigation list containing primary domain sections.
 */
export const SidebarNav = ({
  id = 'sidebar-nav',
  className = '',
  isCollapsed = false,
}) => {
  const location = useLocation();
  const navigate = useNavigate();

  const isActive = (path) => {
    if (path === '/settings/org') return location.pathname.startsWith('/settings');
    if (path === '/docs') return location.pathname.startsWith('/docs');
    if (path === '/library/adapters') return location.pathname.startsWith('/library') || location.pathname.startsWith('/udfs');
    if (path === '/notifyhub/channels') return location.pathname.startsWith('/notifyhub');
    return location.pathname === path || location.pathname.startsWith(`${path}/`);
  };

  return (
    <nav id={id} aria-label="Main Navigation" className={`flex-1 overflow-y-auto px-2 py-3 space-y-1 ${className}`} style={{ overflowX: 'hidden' }}>
      {NAV_ITEMS.map((item) => (
        <SidebarNavItem
          key={item.path}
          item={item}
          isActive={isActive(item.path)}
          isCollapsed={isCollapsed}
          onClick={() => navigate(item.path)}
        />
      ))}
    </nav>
  );
};

export default SidebarNav;
