import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { authApi, isQuotaReached } from '../../services/authApi';
import { ApiGuard, BarLoader, Button, SkeletonLoader } from '../../components/common';
import {
  PipelineDashboardHeader,
  PipelineDashboardModals,
  PipelineFilterToolbar,
  PipelineGridBody,
  PipelineKpiGrid,
  PipelineTableView,
  usePipelineDashboardData,
} from '../../components/pipeline/dashboard';
import { ForbiddenPage } from '../ErrorPage';

export const PipelineDashboardPage = ({ id = 'pipeline-dashboard-page' }) => {
  const navigate = useNavigate();
  const d = usePipelineDashboardData();
  const [pipelinesQuotaReached, setPipelinesQuotaReached] = useState(false);

  useEffect(() => {
    authApi.getOrgQuotas()
      .then((res) => setPipelinesQuotaReached(isQuotaReached(res?.data || res, 'pipelines')))
      .catch(() => {});
  }, []);

  if (!d.canViewPipeline) {
    return (
      <ForbiddenPage
        id={`${id}-forbidden`}
        missingPermission="pipeline:view"
        message="You don't have permission to view pipelines."
      />
    );
  }

  const loadingEl = (
    <div id={`${id}-loading`} className="p-4 space-y-4">
      <BarLoader id={`${id}-bar-loader`} />
      <SkeletonLoader id={`${id}-skeleton`} variant="table-row" count={5} />
    </div>
  );

  return (
    <ApiGuard error={d.error} loading={d.loading} loadingComponent={loadingEl}>
      <div id={id} className="ds-pipeline-dashboard flex flex-col w-full max-w-7xl mx-auto h-[calc(100vh-7rem)] overflow-hidden gap-3.5">
        <PipelineDashboardHeader
          id={`${id}-header`}
          canCreatePipeline={d.canCreatePipeline}
          quotaReached={pipelinesQuotaReached}
          onImportClick={() => d.setShowImportModal(true)}
          onNewPipelineClick={() => navigate('/pipelines/new')}
        />
        <PipelineKpiGrid id={`${id}-kpis`} counts={d.counts} />
        <PipelineFilterToolbar
          id={`${id}-toolbar`}
          namespaces={d.namespaces}
          selectedNamespaces={d.selectedNamespaces}
          onToggleNamespace={d.toggleNamespace}
          onClearNamespaces={() => d.setSelectedNamespaces([])}
          onCreateNamespaceClick={() => d.setShowCreateNs(true)}
          canCreateNamespace={d.canCreateNamespace}
          search={d.search}
          onSearchChange={d.setSearch}
          viewMode={d.viewMode}
          onViewModeChange={d.setViewMode}
        />

        <div id={`${id}-content-area`} className="flex-1 min-h-0 flex flex-col overflow-hidden">
          {d.filteredPipelines.length === 0 ? (
            <div className="w-full bg-white border border-dashed border-slate-300 rounded-xl p-12 text-center shadow-xs">
              <i className="fa-solid fa-diagram-project text-3xl text-slate-300 mb-3 block" />
              <p className="text-base font-bold text-slate-800 mb-1">No matching pipelines</p>
              <p className="text-xs text-slate-500 mb-4">Try clearing filters or create a new data pipeline.</p>
              <Button variant="primary" className="btn-create" onClick={() => navigate('/pipelines/new')} disabled={!d.canCreatePipeline || pipelinesQuotaReached}>New Pipeline</Button>
            </div>
          ) : d.viewMode === 'grid' ? (
            <div id={`${id}-grid-scroll-wrap`} className="flex-1 min-h-0 overflow-y-auto pr-1">
              <PipelineGridBody
                id={`${id}-grid-body`}
                filteredPipelines={d.filteredPipelines}
                groupedPipelines={d.groupedPipelines}
                draggingPipelineId={d.draggingPipelineId}
                search={d.search}
                selectedNamespaces={d.selectedNamespaces}
                navigate={navigate}
                onDragStart={d.setDraggingPipelineId}
                onDropPipeline={d.handleDropPipeline}
                dragOverNs={d.dragOverNs}
                setDragOverNs={d.setDragOverNs}
              />
            </div>
          ) : (
            <PipelineTableView id={`${id}-table-view`} pipelines={d.filteredPipelines} navigate={navigate} />
          )}
        </div>

        <PipelineDashboardModals
          id={`${id}-modals`}
          showCreateNs={d.showCreateNs}
          onCloseCreateNs={() => d.setShowCreateNs(false)}
          onNamespaceCreated={(ns) => d.setNamespaces((prev) => [...prev, ns])}
          showImportModal={d.showImportModal}
          onCloseImport={() => d.setShowImportModal(false)}
          onImportSuccess={() => d.fetchAllData()}
        />
      </div>
    </ApiGuard>
  );
};

export default PipelineDashboardPage;
