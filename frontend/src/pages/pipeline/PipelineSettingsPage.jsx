import PipelineSettingsOriginal from '../PipelineSettings';

/**
 * PipelineSettingsPage container (<= 100 lines).
 * Constrains height to screen height minus header height (calc(100vh - 50px))
 * to prevent viewport overflow issues.
 */
export const PipelineSettingsPage = (props) => (
  <div
    id="pipeline-settings-page"
    className="pipeline-settings-viewport w-full flex flex-col"
    style={{
      overflow: 'hidden',
      height: 'calc(100vh - 100px)',
      maxHeight: 'calc(100vh - 100px)',
    }}
  >
    <PipelineSettingsOriginal {...props} />
  </div>
);

export default PipelineSettingsPage;
