import React, { useEffect, useState } from 'react';
import { ApiGuard, BarLoader, Button, SkeletonLoader } from '../components/common';
import SettingsTabs from '../components/common/SettingsTabs';
import { OrgPreviewCard, OrgDetailsForm, OrgDangerZoneCard, OrgQuotasUsageCard } from '../components/settings';
import { useAuth } from '../contexts/AuthContext';
import { useNotification } from '../contexts/NotificationContext';
import { authApi } from '../services/authApi';

export const OrgSettingsPage = () => {
  const { user, updateUser, refreshOrganizations, hasPermission } = useAuth();
  const [org, setOrg] = useState(null);
  const [name, setName] = useState('');
  const [logoUrl, setLogoUrl] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(true);
  const notification = useNotification();
  const canEditOrg = hasPermission('org:manage_roles') || hasPermission('org:manage_members') || !!user?.orgOwner;

  useEffect(() => {
    let mounted = true;
    const fetchOrg = async () => {
      setLoading(true);
      try {
        const res = await authApi.getOrg();
        const data = res.data || {};
        if (mounted) {
          setOrg(data);
          setName(data.name || user?.orgName || '');
          setLogoUrl(data.logoUrl || '');
        }
      } catch (err) {
        if (mounted) { setError(err); setName(user?.orgName || ''); }
      } finally {
        if (mounted) setLoading(false);
      }
    };
    fetchOrg();
    return () => { mounted = false; };
  }, [user?.orgName]);

  const isChanged = org && (name.trim() !== (org.name || '') || (logoUrl.trim() || '') !== (org.logoUrl || ''));

  const handleCancel = () => {
    if (org) { setName(org.name || ''); setLogoUrl(org.logoUrl || ''); setError(null); }
  };

  const handleSave = async (e) => {
    if (e) e.preventDefault();
    if (!name.trim() || !canEditOrg || saving) return;
    setSaving(true);
    try {
      const payload = { name: name.trim(), logoUrl: logoUrl.trim() || null };
      const res = await authApi.updateOrg(payload);
      const updated = res.data || { ...org, ...payload };
      setOrg(updated);
      setName(updated.name);
      setLogoUrl(updated.logoUrl || '');
      notification.success('Organization details updated successfully');
      updateUser?.({ orgName: updated.name });
      refreshOrganizations?.();
    } catch (err) {
      notification.error(err.message || 'Failed to update organization');
    } finally { setSaving(false); }
  };

  return (
    <ApiGuard error={error} loading={loading} loadingComponent={<div><BarLoader /><div className="w-full grid grid-cols-1 md:grid-cols-2 gap-4 mt-6"><SkeletonLoader variant="card" count={4} /></div></div>}>
      <div id="org-settings-page" className="ds-org-settings-page max-w-7xl mx-auto pb-12 flex flex-col gap-4">
        <SettingsTabs
          title="Organization Settings"
          subtitle="Manage profile, authentication policies, audit retention, and enterprise quotas"
          actions={
            canEditOrg && (
              <div className="flex items-center gap-2">
                {isChanged && (
                  <Button variant="secondary" disabled={saving} onClick={handleCancel}>
                    Cancel
                  </Button>
                )}
                <Button variant="primary" disabled={!isChanged || !name?.trim() || saving} onClick={handleSave}>
                  {saving ? 'Saving...' : 'Save Changes'}
                </Button>
              </div>
            )
          }
        />
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-5 items-start">
          <div className="lg:col-span-2 flex flex-col gap-5">
            <OrgDetailsForm org={org} name={name} onNameChange={setName} logoUrl={logoUrl} onLogoUrlChange={setLogoUrl} canEditOrg={canEditOrg} saving={saving} isChanged={isChanged} onCancel={handleCancel} onSave={handleSave} />
            <OrgDangerZoneCard />
          </div>
          <div className="flex flex-col gap-5">
            <OrgPreviewCard name={name || user?.orgName} logoUrl={logoUrl} memberCount={org?.memberCount} createdAt={org?.createdAt} createdBy={org?.createdBy} />
            <OrgQuotasUsageCard />
          </div>
        </div>
      </div>
    </ApiGuard>
  );
};

export default OrgSettingsPage;