import { BookOpen } from 'lucide-react';
import { useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import SidebarFooter from './SidebarFooter';
import SidebarHeader from './SidebarHeader';
import SidebarNav from './SidebarNav';
import SidebarNotifications from './SidebarNotifications';

const STORAGE_KEY = 'is_collapse';

const getInitialCollapsed = () => {
  try {
    const saved = localStorage.getItem(STORAGE_KEY) ?? localStorage.getItem('is_collapsed');
    return saved !== null ? JSON.parse(saved) : false;
  } catch {
    return false;
  }
};

const SidebarDocumentation = ({ isCollapsed }) => {
  const navigate = useNavigate();
  const location = useLocation();

  return <div className="px-2 pb-2">
    <button
      type="button"
      onClick={() => navigate('/docs')}
      title="Documentation"
      className={`w-full flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm font-medium transition-colors cursor-pointer ${
        location.pathname.startsWith('/docs')
          ? 'bg-indigo-50 text-indigo-700 font-semibold'
          : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
      } ${isCollapsed ? 'justify-center px-2' : ''}`}
    >
      <BookOpen className="w-4 h-4 shrink-0" />
      {!isCollapsed && <span>Documentation</span>}
    </button>
  </div>
}

/**
 * Collapsible responsive Sidebar navigation component (<= 100 lines).
 */
export const Sidebar = ({
  id = 'app-sidebar',
  className = '',
  isCollapsed: controlledCollapsed,
  onToggleCollapse: controlledToggle,
}) => {
  const [internalCollapsed, setInternalCollapsed] = useState(getInitialCollapsed);
  const navigate = useNavigate();
  const location = useLocation();

  const isCollapsed = controlledCollapsed !== undefined ? controlledCollapsed : internalCollapsed;
  const toggleCollapse = controlledToggle || (() => {
    setInternalCollapsed((prev) => {
      const next = !prev;
      try {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
      } catch {}
      return next;
    });
  });

  return (
    <aside
      id={id}
      aria-label="Application Sidebar"
      className={`fixed left-0 top-0 h-screen z-40 bg-white border-r border-surface-200 flex flex-col transition-all duration-200 ease-in-out
        ${isCollapsed ? 'w-16' : 'w-60'} ${className}`}
      style={{ overflow: 'hidden' }}
    >
      <SidebarHeader
        isCollapsed={isCollapsed}
        onToggleCollapse={toggleCollapse}
      />

      <SidebarNav isCollapsed={isCollapsed} />
      <div className="mt-auto flex flex-col">
        <SidebarNotifications isCollapsed={isCollapsed} />
        <SidebarDocumentation isCollapsed={isCollapsed} />
        <SidebarFooter isCollapsed={isCollapsed} />
      </div>
    </aside>
  );
};

export default Sidebar;
