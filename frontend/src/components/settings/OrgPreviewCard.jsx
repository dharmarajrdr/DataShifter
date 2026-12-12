import React from 'react';

export const OrgPreviewCard = ({
  id = 'org-preview-card',
  name,
  logoUrl,
  memberCount,
  createdAt,
  createdBy,
  fallbackInitial = 'O',
}) => {
  const formattedDate = createdAt
    ? new Date(createdAt).toLocaleDateString('en-US', {
        year: 'numeric',
        month: 'short',
        day: 'numeric',
      })
    : null;

  return (
    <div
      id={id}
      className="rounded-2xl bg-white p-2 border border-slate-200/80 shadow-[0_1px_2px_rgba(0,0,0,0.04),0_8px_24px_rgba(15,23,42,0.05)]"
    >
      <div className="rounded-lg bg-gradient-to-br from-slate-50/90 to-indigo-50/40 border border-slate-200/60 p-4 space-y-4">
        <div className="flex items-center gap-3.5">
          <div
            id={`${id}-avatar`}
            className="w-12 h-12 rounded-xl bg-white border border-indigo-200/80 flex items-center justify-center text-lg font-bold text-indigo-600 overflow-hidden shrink-0 shadow-[0_1px_2px_rgba(79,70,229,0.12)]"
          >
            {logoUrl?.trim() ? (
              <img
                src={logoUrl.trim()}
                alt={name || 'Org'}
                className="w-full h-full object-cover"
                onError={(e) => { e.target.style.display = 'none'; }}
              />
            ) : (
              (name || fallbackInitial).charAt(0).toUpperCase()
            )}
          </div>
          <div className="min-w-0 flex-1">
            <div className="text-[10px] font-semibold uppercase tracking-wider text-indigo-600">
              Organization
            </div>
            <h2 id={`${id}-name`} className="text-base font-bold text-slate-900 leading-tight truncate">
              {name || 'Organization'}
            </h2>
          </div>
        </div>

        <div className="grid grid-cols-2 gap-2.5 pt-3 border-t border-slate-200/70">
          {memberCount !== undefined && (
            <div className="rounded-lg bg-white/90 border border-slate-200/70 px-3 py-2">
              <div className="text-[10px] font-medium uppercase tracking-wider text-slate-400">Members</div>
              <div id={`${id}-members`} className="mt-0.5 text-sm font-semibold text-slate-900 tabular-nums">
                {memberCount}
              </div>
            </div>
          )}
          {formattedDate && (
            <div className="rounded-lg bg-white/90 border border-slate-200/70 px-3 py-2">
              <div className="text-[10px] font-medium uppercase tracking-wider text-slate-400">Created</div>
              <div className="mt-0.5 text-xs font-semibold text-slate-800">{formattedDate}</div>
            </div>
          )}
          {createdBy && (
            <div className="col-span-2 rounded-lg bg-white/90 border border-slate-200/70 px-3 py-2">
              <div className="text-[10px] font-medium uppercase tracking-wider text-slate-400">Created by</div>
              <div className="mt-0.5 text-xs font-medium text-slate-700 truncate">{createdBy}</div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};

export default OrgPreviewCard;
