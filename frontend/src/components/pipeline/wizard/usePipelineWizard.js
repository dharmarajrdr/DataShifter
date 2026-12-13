import { useCallback, useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { useNotification } from '../../../contexts/NotificationContext';
import { connectionApi, namespaceApi, pipelineApi } from '../../../services/api';
import { validateWizardStep } from './wizardValidation';
import useInstalledAdapters from './useInstalledAdapters';

/**
 * Custom hook managing 5-Step Pipeline Wizard state & actions (<= 100 lines).
 */
export const usePipelineWizard = () => {
  const [searchParams, setSearchParams] = useSearchParams();
  const [draftId, setDraftId] = useState(() => searchParams.get('draftId') || null);
  const [step, setStep] = useState(() => {
    const s = Number(searchParams.get('step'));
    return Number.isFinite(s) && s >= 0 && s <= 4 ? s : 0;
  });
  const [namespaces, setNamespaces] = useState([]);
  const [connections, setConnections] = useState([]);
  const [creating, setCreating] = useState(false);
  const [savingStep, setSavingStep] = useState(false);
  const [loadingInit, setLoadingInit] = useState(true);
  const [errors, setErrors] = useState({});
  const [showCreateNs, setShowCreateNs] = useState(false);

  const [config, setConfig] = useState({
    name: '', description: '', namespaceId: '', sourceAdapter: 'postgres-reader',
    targetAdapter: 'oracle-writer', source: '', target: '', s3Bucket: 'datashifter-analytics-lake/raw',
    s3Region: 'us-east-1', s3AccessKey: '', s3SecretKey: '', cdcDirectoryPath: '/u01/app/oracle/dirdat',
    cdcFilePattern: 'aa.*', cdcStartingScn: '', cdcFlushIntervalMs: 200, cdcBatchSize: 500,
    entityPairs: [{ sourceEntity: '', targetEntity: '' }],
  });

  const { sourceAdapters, targetAdapters, loadingAdapters } = useInstalledAdapters(config, setConfig);
  const navigate = useNavigate();
  const notification = useNotification();

  useEffect(() => {
    const initialDraftId = searchParams.get('draftId');
    Promise.allSettled([
      namespaceApi.getAll().then((res) => {
        const list = res.data || [];
        setNamespaces(list);
        const def = list.find((n) => n.name === 'Default');
        if (def) setConfig((p) => (p.namespaceId ? p : { ...p, namespaceId: def.id }));
      }),
      connectionApi.getAll().then((res) => setConnections(res.data || [])),
      initialDraftId
        ? pipelineApi.getById(initialDraftId).then((res) => {
            const d = res?.data;
            if (!d) return;
            setDraftId(d.id);
            setConfig((p) => ({
              ...p,
              name: d.name || p.name,
              description: d.description || '',
              namespaceId: d.namespaceId || p.namespaceId,
              source: d.sourceConnectionId || '',
              target: d.targetConnectionId || '',
              sourceAdapter: d.sourceAdapterId || p.sourceAdapter,
              targetAdapter: d.targetAdapterId || p.targetAdapter,
              cdcDirectoryPath: d.cdcDirectoryPath || p.cdcDirectoryPath,
              cdcFilePattern: d.cdcFilePattern || p.cdcFilePattern,
              entityPairs: Array.isArray(d.tables) && d.tables.length > 0
                ? d.tables.map((t) => ({ sourceEntity: t.sourceTable || '', targetEntity: t.targetMappings?.[0]?.targetTable || t.targetTable || '', sourceSchemaSql: t.sourceSchemaSql || '' }))
                : p.entityPairs,
            }));
          }).catch(() => {})
        : Promise.resolve(),
    ]).finally(() => setLoadingInit(false));
  }, []);

  const validateCurrentStep = useCallback(() => {
    const errs = validateWizardStep(step, config);
    setErrors(errs);
    if (Object.keys(errs).length > 0) {
      const msg = Object.values(errs)[0];
      if (msg && notification?.error) notification.error(msg);
      return false;
    }
    return true;
  }, [step, config, notification]);

  const buildPayload = useCallback((status) => {
    const isCdc = ['oracle-trail', 'oracle-gg-reader', 'postgres-wal', 'postgres-wal-reader'].includes(config.sourceAdapter);
    return {
      name: config.name.trim() || 'Untitled Draft',
      description: config.description?.trim() || '',
      namespaceId: config.namespaceId || null,
      sourceConnectionId: config.source || null,
      targetConnectionId: config.target || null,
      sourceAdapterId: config.sourceAdapter,
      targetAdapterId: config.targetAdapter,
      sourceTables: config.entityPairs.map((p) => p.sourceEntity).filter(Boolean),
      targetTables: config.entityPairs.map((p) => p.targetEntity).filter(Boolean),
      tables: config.entityPairs
        .filter((p) => p.sourceEntity || p.targetEntity)
        .map((p, i) => ({
          sourceTable: p.sourceEntity, targetTable: p.targetEntity,
          sourceSchemaSql: p.sourceSchemaSql || '', executionOrder: i,
        })),
      pipelineMode: isCdc ? 'CDC' : 'BATCH',
      cdcDirectoryPath: config.cdcDirectoryPath,
      cdcFilePattern: config.cdcFilePattern,
      status,
    };
  }, [config]);

  const handleNext = async () => {
    if (!validateCurrentStep()) return;
    const nextStep = Math.min(step + 1, 4);
    setSavingStep(true);
    try {
      const payload = buildPayload('DRAFT');
      let savedId = draftId;
      if (savedId) {
        await pipelineApi.update(savedId, payload);
      } else {
        const res = await pipelineApi.create(payload);
        savedId = res?.data?.id || null;
        if (savedId) setDraftId(savedId);
      }
      if (savedId) setSearchParams({ draftId: savedId, step: String(nextStep) }, { replace: true });
    } catch (err) {
      notification.error(err?.message || 'Failed to auto-save draft');
    } finally {
      setSavingStep(false);
    }
    setStep(nextStep);
  };

  const handleBack = () => {
    if (step === 0) navigate('/pipelines');
    else {
      const prevStep = Math.max(step - 1, 0);
      if (draftId) setSearchParams({ draftId, step: String(prevStep) }, { replace: true });
      setStep(prevStep);
    }
  };

  const handleCreate = async () => {
    setCreating(true);
    try {
      const payload = buildPayload('NOT_VALIDATED');
      const res = draftId
        ? await pipelineApi.update(draftId, payload)
        : await pipelineApi.create(payload);
      const finalId = res?.data?.id || draftId;
      notification.success(`Pipeline "${config.name.trim()}" created successfully!`);
      navigate(finalId ? `/pipelines/${finalId}/mapping` : '/pipelines');
    } catch (err) {
      notification.error(err.message || 'Failed to create pipeline');
    } finally { setCreating(false); }
  };

  return {
    step, setStep, config, setConfig, namespaces, setNamespaces, connections,
    creating, errors, showCreateNs, setShowCreateNs, handleNext, handleBack, handleCreate,
    sourceAdapters, targetAdapters, loadingAdapters,
    loading: loadingInit || loadingAdapters || savingStep,
  };
};

export default usePipelineWizard;
