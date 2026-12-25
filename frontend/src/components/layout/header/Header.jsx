import { Activity } from 'lucide-react';
import React from 'react';
import { Link, useLocation } from 'react-router-dom';

/**
 * Minimal Header bar with navicon sidebar toggle, breadcrumbs, and page actions.
 */
export const Header = ({
  id = 'app-header',
  className = '',
  breadcrumbs,
  actions,
  isSidebarCollapsed = false,
  onToggleSidebar,
}) => {
  const location = useLocation();

  const defaultCrumbs = location.pathname
    .split('/')
    .filter(Boolean)
    .map((part, index, arr) => {
      const url = `/${arr.slice(0, index + 1).join('/')}`;
      const label = part.charAt(0).toUpperCase() + part.slice(1).replace(/-/g, ' ');
      const isLast = index === arr.length - 1;
      return { label, url, isLast };
    });

  const crumbs = breadcrumbs || defaultCrumbs;

  return (
    <header
      id={id}
      className={`sticky top-0 z-30 h-[53px] bg-white/95 backdrop-blur-sm border-b border-surface-200 px-4 flex items-center justify-between shrink-0 select-none shadow-xs transition-shadow ${className}`}
    >
      <div className="flex items-center gap-2.5">
        {onToggleSidebar && (
          <button
            id="sidebar-collapse-toggle"
            type="button"
            onClick={onToggleSidebar}
            aria-label={isSidebarCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            aria-expanded={!isSidebarCollapsed}
            className="p-1.5 -ml-1 rounded-md text-content-secondary hover:text-content-primary hover:bg-surface-100 transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand cursor-pointer"
            title={isSidebarCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          >
            <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
              <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M4 6h16M4 12h16M4 18h16" />
            </svg>
          </button>
        )}
        <nav aria-label="Breadcrumbs" className="flex items-center gap-1.5 text-xs text-content-secondary">
          <Link to="/pipelines" className="hover:text-content-primary transition-colors">App</Link>
          {crumbs.map((crumb, idx) => (
            <React.Fragment key={crumb.url || idx}>
              <span className="text-surface-300" aria-hidden="true">/</span>
              {crumb.isLast ? (
                <span className="font-semibold text-content-primary truncate max-w-[200px]" aria-current="page">
                  {crumb.label}
                </span>
              ) : (
                <Link to={crumb.url} className="hover:text-content-primary transition-colors truncate max-w-[150px]">
                  {crumb.label}
                </Link>
              )}
            </React.Fragment>
          ))}
        </nav>
      </div>

      <div id={id ? `${id}-actions` : undefined} className="flex items-center gap-2.5">
        {actions}
        <Link
          to="/status"
          title="System Status"
          aria-label="System Status"
          className="inline-flex h-8 w-8 items-center justify-center rounded-md text-content-secondary hover:text-content-primary hover:bg-surface-100 transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand"
        >
          <Activity className="h-4 w-4" />
        </Link>
      </div>
    </header>
  );
};

export default Header;
