import { useEffect, useState } from 'react';
import { BORDER_RADIUS, COLORS, FONT, SPACING } from '../../../constants/design';
import { notifyHubApi } from '../../../services/api';
import { SingleSelectDropdown, Toggle } from '../../common';
import { SectionTitle, SettingRow } from './PipelineSettingsCommon';

export const PipelineSettingsDlqCard = ({ pipelineId, settings, update }) => {
  const [channels, setChannels] = useState([]);
  const [loadingChannels, setLoadingChannels] = useState(false);

  useEffect(() => {
    let active = true;
    setLoadingChannels(true);
    notifyHubApi
      .getChannels(pipelineId)
      .then((res) => {
        if (!active) return;
        const list = Array.isArray(res?.data) ? res.data : Array.isArray(res) ? res : [];
        setChannels(list);
      })
      .catch(() => {
        if (active) setChannels([]);
      })
      .finally(() => {
        if (active) setLoadingChannels(false);
      });
    return () => {
      active = false;
    };
  }, [pipelineId]);

  const channelOptions = channels.map((ch) => ({
    value: ch.id,
    label: ch.name || ch.id,
    sublabel: ch.type || undefined,
  }));

  return (
    <div className="bg-white border border-slate-200 rounded-xl p-6 shadow-xs mb-6">
      <SectionTitle
        title="Dead Letter Queue (DLQ)"
        subtitle="Configure failed record retention, startup cleanup, and webhook alerts."
      />
      <SettingRow
        label="Enable DLQ"
        description="Route failed records to the Dead Letter Queue instead of dropping them."
      >
        <Toggle
          checked={Boolean(settings.dlqEnabled)}
          onChange={(v) => update('dlqEnabled', v)}
        />
      </SettingRow>
      <SettingRow
        label="DLQ TTL (hours)"
        description="Number of hours to retain DLQ events before automatic expiration."
      >
        <input
          type="number"
          min={1}
          value={settings.dlqTtlHours ?? 168}
          onChange={(e) => update('dlqTtlHours', Number(e.target.value))}
          style={{
            width: '90px',
            padding: `${SPACING.xxs} ${SPACING.xs}`,
            border: `1px solid ${COLORS.border.light}`,
            borderRadius: BORDER_RADIUS.sm,
            fontSize: FONT.size.sm,
            textAlign: 'right',
            fontFamily: 'monospace',
          }}
        />
      </SettingRow>
      <SettingRow
        label="Clear DLQ on Start"
        description="Purge existing DLQ events when the pipeline starts."
      >
        <Toggle
          checked={Boolean(settings.clearDlqOnStart)}
          onChange={(v) => update('clearDlqOnStart', v)}
        />
      </SettingRow>
      <SettingRow
        label="Webhook Channel"
        description="NotifyHub channel to alert when records are sent to the DLQ."
      >
        <SingleSelectDropdown
          options={channelOptions}
          value={settings.dlqWebhookChannelId ?? null}
          onChange={(v) => update('dlqWebhookChannelId', v)}
          placeholder={loadingChannels ? 'Loading channels...' : 'Select webhook channel...'}
          disabled={loadingChannels}
        />
      </SettingRow>
    </div>
  );
};

export default PipelineSettingsDlqCard;
