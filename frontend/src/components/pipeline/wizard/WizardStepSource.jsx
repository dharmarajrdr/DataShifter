import { Link } from 'react-router-dom';
import AdapterSelectDropdown from './AdapterSelectDropdown';
import { BarLoader, SkeletonLoader } from '../../common';
import WizardSourceFields from './WizardSourceFields';

/**
 * Step 2: Source Adapter Selection & Dynamic Parameters (<= 100 lines).
 */
export const WizardStepSource = ({
  id = 'wizard-step-source',
  config,
  setConfig,
  connections = [],
  errors = {},
  adapters,
  loading = false,
}) => {
  const adapterList = Array.isArray(adapters) ? adapters : [];
  const selectedAdapter = config.sourceAdapter || adapterList[0]?.id || '';

  const handleSelectAdapter = (adapterId) => {
    const isCdc = adapterId === 'oracle-trail' || adapterId === 'oracle-gg-reader' || adapterId === 'postgres-wal' || adapterId === 'postgres-wal-reader';
    setConfig({
      ...config,
      sourceAdapter: adapterId,
      pipelineMode: isCdc ? 'CDC' : 'BATCH',
      cdcLogType: (adapterId === 'oracle-trail' || adapterId === 'oracle-gg-reader') ? 'ORACLE_TRAIL' : (adapterId === 'postgres-wal' || adapterId === 'postgres-wal-reader') ? 'POSTGRES_WAL' : null,
      cdcFilePattern: (adapterId === 'oracle-trail' || adapterId === 'oracle-gg-reader') ? 'aa.*' : (adapterId === 'postgres-wal' || adapterId === 'postgres-wal-reader') ? '000000010000.*' : '',
    });
  };

  return (
    <div id={id} className="wizard-step-source-panel w-full py-2">
      <div id={`${id}-header`} className="mb-4">
        <h3 id={`${id}-title`} className="text-base font-semibold text-slate-900">
          Select Source Adapter
        </h3>
        <p id={`${id}-subtitle`} className="text-xs text-slate-500 mt-0.5">
          Choose your data source technology. Relevant parameters and reader controls adapt below.
        </p>
      </div>

      <AdapterSelectDropdown
        id={id}
        label="Installed Adapters"
        adapters={adapterList}
        selectedId={selectedAdapter}
        onSelect={handleSelectAdapter}
      />

      {loading ? (
        <div className="space-y-4">
          <BarLoader />
          <SkeletonLoader variant="card" count={2} />
        </div>
      ) : adapterList.length === 0 ? (
        <div className="p-4 rounded-xl bg-amber-50 border border-amber-200 text-amber-800 text-xs">
          No source adapters installed. Install a reader adapter from the <Link to="/marketplace" className="underline font-semibold hover:text-amber-950">Marketplace</Link> first.
        </div>
      ) : (
        <WizardSourceFields
          id={`${id}-fields`}
          adapter={selectedAdapter}
          adapterObj={adapterList.find((a) => a.id === selectedAdapter || a.adapterKey === selectedAdapter || a.alias === selectedAdapter)}
          config={config}
          setConfig={setConfig}
          connections={connections}
          errors={errors}
        />
      )}
    </div>
  );
};

export default WizardStepSource;
