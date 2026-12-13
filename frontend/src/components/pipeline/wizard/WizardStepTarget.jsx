import { Link } from 'react-router-dom';
import AdapterSelectDropdown from './AdapterSelectDropdown';
import { BarLoader, SkeletonLoader } from '../../common';
import WizardTargetFields from './WizardTargetFields';

/**
 * Step 3: Target Destination Adapter Selection & Credentials (<= 100 lines).
 */
export const WizardStepTarget = ({
  id = 'wizard-step-target',
  config,
  setConfig,
  connections = [],
  errors = {},
  adapters,
  loading = false,
}) => {
  const adapterList = Array.isArray(adapters) ? adapters : [];
  const selectedAdapter = config.targetAdapter || adapterList[0]?.id || '';

  const handleSelectAdapter = (adapterId) => {
    setConfig({
      ...config,
      targetAdapter: adapterId,
    });
  };

  return (
    <div id={id} className="wizard-step-target-panel w-full py-2">
      <div id={`${id}-header`} className="mb-4">
        <h3 id={`${id}-title`} className="text-base font-semibold text-slate-900">
          Select Target Destination Adapter
        </h3>
        <p id={`${id}-subtitle`} className="text-xs text-slate-500 mt-0.5">
          Choose where data should land. Security credentials and storage options adapt below.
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
          No target adapters installed. Install a writer adapter from the <Link to="/marketplace" className="underline font-semibold hover:text-amber-950">Marketplace</Link> first.
        </div>
      ) : (
        <WizardTargetFields
          id={`${id}-fields`}
          adapter={selectedAdapter}
          config={config}
          setConfig={setConfig}
          connections={connections}
          errors={errors}
        />
      )}
    </div>
  );
};

export default WizardStepTarget;
