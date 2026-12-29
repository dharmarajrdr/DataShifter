import { BORDER_RADIUS, COLORS, FONT, SPACING } from '../../../constants/design';
import { SETTINGS } from '../../../constants/literals';
import { Toggle } from '../../common';
import { SectionTitle, SettingRow } from './PipelineSettingsCommon';
import PipelineSettingsDlqCard from './PipelineSettingsDlqCard';

export const PipelineSettingsErrorCard = ({ settings, update , pipelineId }) => (
  <>
    <div className="bg-white border border-slate-200 rounded-xl p-6 shadow-xs mb-6">
      <SectionTitle title={SETTINGS.errorHandling.title} subtitle={SETTINGS.errorHandling.subtitle} />
      <SettingRow label={SETTINGS.errorHandling.logSourceRow} description={SETTINGS.errorHandling.logSourceRowDesc}>
        <Toggle checked={Boolean(settings.logSourceRow)} onChange={(v) => update('logSourceRow', v)} />
      </SettingRow>
      <SettingRow label="Clear logs before starting apps" description="When enabled (default), existing error logs will be purged before each run. If disabled, logs persist across runs until manually cleared.">
        <Toggle checked={settings.clearLogsOnStart !== false} onChange={(v) => update('clearLogsOnStart', v)} />
      </SettingRow>
      <SettingRow label={SETTINGS.errorHandling.ignoreExceptions} description={SETTINGS.errorHandling.ignoreExceptionsDesc}>
        <Toggle checked={Boolean(settings.ignoreExceptions)} onChange={(v) => update('ignoreExceptions', v)} />
      </SettingRow>
      {Boolean(settings.ignoreExceptions) && (
        <div className="pl-4 ml-2 border-l-2 border-indigo-100">
          <SettingRow label={SETTINGS.errorHandling.maxThreshold} description={SETTINGS.errorHandling.maxThresholdDesc}>
            <input
              type="number"
              value={settings.maxErrorThreshold ?? 0}
              onChange={(e) => update('maxErrorThreshold', Number(e.target.value))}
              style={{ width: '80px', padding: `${SPACING.xxs} ${SPACING.xs}`, border: `1px solid ${COLORS.border.light}`, borderRadius: BORDER_RADIUS.sm, fontSize: FONT.size.sm, textAlign: 'right', fontFamily: 'monospace' }}
            />
          </SettingRow>
          <PipelineSettingsDlqCard pipelineId={pipelineId} settings={settings} update={update} />
        </div>
      )}
    </div>

    <div className="bg-white border border-slate-200 rounded-xl p-6 shadow-xs mb-6">
      <SectionTitle title="Data privacy" subtitle="Control whether migrated data is visible in the Live Monitor." />
      <SettingRow label="Preview in-flight records" description="When enabled, the Live Monitor shows a real-time preview of records being migrated. Disable for confidential data.">
        <Toggle checked={settings.previewInflightRecords !== false} onChange={(v) => update('previewInflightRecords', v)} />
      </SettingRow>
    </div>
  </>
);

export default PipelineSettingsErrorCard;
