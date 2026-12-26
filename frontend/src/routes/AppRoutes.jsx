import { Navigate, Outlet, Route, Routes } from 'react-router-dom';
import AuthLayout from '../components/auth/AuthLayout';
import ProtectedRoute from '../components/auth/ProtectedRoute';
import SubscriptionGuard from '../components/auth/SubscriptionGuard';
import AppLayout from '../components/layout/AppLayout';
import { useAuth } from '../contexts/AuthContext';
import {
  BeetelAgentPage, BillingPage, ColumnMappingBoard, ConnectionsManager,
  DocsPage, ErrorLogViewer,
  ForbiddenPage,
  ForgotPasswordPage, LiveMonitor, LoginPage,
  MembersPage,
  NotFoundPage,
  NotifyHubPage,
  OnboardPage, OrgApiKeysPage, OrgSettingsPage, PipelineDashboard,
  PipelineSettings, PipelineWizard,
  ResetPasswordPage, RolesPage,
  ServerErrorPage,
  SignupPage, UdfLibrary, UserProfile,
  WorkflowBuilderPage, WorkflowDashboard, WorkflowMonitor, WorkflowSettings,
} from '../pages';
import MarketplacePage from '../pages/marketplace/MarketplacePage';
import LandingPage from '../pages/LandingPage';
import RoadmapPage from '../pages/roadmap/RoadmapPage';
import StatusPage from '../pages/StatusPage';
import DeploymentGroupsPage from '../pages/DeploymentGroupsPage';
import { PipelineRedirect, WorkflowRedirect } from './RouteRedirects';
const LibraryRedirect = () => {
  const { hasPermission } = useAuth();
  return <Navigate to={!hasPermission('adapter:view') && hasPermission('udf:view') ? '/library/udfs' : '/library/adapters'} replace />;
};

/**
 * Top-level application routes configuration (<= 100 lines).
 */
export const AppRoutes = () => (
  <div id="app-routes-container" className="app-routes-container min-h-screen">
    <Routes>
      {/* Public landing & standalone pages */}
      <Route path="/" element={<LandingPage />} />
      <Route path="/roadmap" element={<RoadmapPage />} />
      <Route path="/status" element={<StatusPage />} />

      {/* Standalone pages */}
      <Route element={<AuthLayout />}>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/signup" element={<SignupPage />} />
        <Route path="/onboard" element={<OnboardPage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/reset-password" element={<ResetPasswordPage />} />
      </Route>
      <Route path="/docs" element={<DocsPage />} />

      {/* Authenticated app shell */}
      <Route element={<ProtectedRoute><AppLayout /></ProtectedRoute>}>
        <Route path="/" element={<Navigate to="/pipelines" replace />} />
        <Route path="/marketplace" element={<SubscriptionGuard><MarketplacePage /></SubscriptionGuard>} />
        <Route path="/deployment-groups" element={<SubscriptionGuard><DeploymentGroupsPage /></SubscriptionGuard>} />
        <Route path="/settings/billing" element={<BillingPage />} />

        {/* Pipelines module */}
        <Route path="/pipelines" element={<SubscriptionGuard><ProtectedRoute permission="pipeline:view"><Outlet /></ProtectedRoute></SubscriptionGuard>}>
          <Route index element={<PipelineDashboard />} />
          <Route path="new" element={<ProtectedRoute permission="pipeline:create"><PipelineWizard /></ProtectedRoute>} />
          <Route path=":pipelineId" element={<PipelineRedirect />} />
          <Route path=":pipelineId/monitor" element={<ProtectedRoute permission="monitor:view"><LiveMonitor /></ProtectedRoute>} />
          <Route path=":pipelineId/mapping" element={<ProtectedRoute anyOf={['pipeline:column-mapping', 'pipeline:edit']}><ColumnMappingBoard /></ProtectedRoute>} />
          <Route path=":pipelineId/errors" element={<ProtectedRoute permission="monitor:view_errors"><ErrorLogViewer /></ProtectedRoute>} />
          <Route path=":pipelineId/errors/dlq" element={<ProtectedRoute permission="monitor:view_errors"><ErrorLogViewer /></ProtectedRoute>} />
          <Route path=":pipelineId/settings" element={<ProtectedRoute permission="pipeline:settings"><PipelineSettings /></ProtectedRoute>} />
        </Route>

        {/* Workflows module */}
        <Route path="/workflows" element={<SubscriptionGuard><ProtectedRoute permission="workflow:view"><Outlet /></ProtectedRoute></SubscriptionGuard>}>
          <Route index element={<WorkflowDashboard />} />
          <Route path="new" element={<ProtectedRoute permission="workflow:create"><WorkflowBuilderPage /></ProtectedRoute>} />
          <Route path=":workflowId" element={<WorkflowRedirect />} />
          <Route path=":workflowId/edit" element={<ProtectedRoute permission="workflow:edit"><WorkflowBuilderPage /></ProtectedRoute>} />
          <Route path=":workflowId/monitor" element={<ProtectedRoute permission="workflow:view"><WorkflowMonitor /></ProtectedRoute>} />
          <Route path=":workflowId/errors" element={<ProtectedRoute permission="monitor:view_errors"><WorkflowMonitor /></ProtectedRoute>} />
          <Route path=":workflowId/settings" element={<Navigate to="general" replace />} />
          <Route path=":workflowId/settings/general" element={<ProtectedRoute anyOf={['workflow:edit', 'workflow:delete']}><WorkflowSettings /></ProtectedRoute>} />
          <Route path=":workflowId/settings/permissions" element={<ProtectedRoute anyOf={['workflow:edit', 'workflow:delete']}><WorkflowSettings /></ProtectedRoute>} />
        </Route>

        {/* Connectors & tooling */}
        <Route path="/connections" element={<SubscriptionGuard><ProtectedRoute permission="connection:view"><ConnectionsManager /></ProtectedRoute></SubscriptionGuard>} />
        <Route path="/library" element={<LibraryRedirect />} />
        <Route path="/library/:tab" element={<SubscriptionGuard><ProtectedRoute anyOf={['adapter:view', 'udf:view']}><UdfLibrary /></ProtectedRoute></SubscriptionGuard>} />
        <Route path="/udfs" element={<Navigate to="/library/udfs" replace />} />
        <Route path="/beetel" element={<SubscriptionGuard><BeetelAgentPage /></SubscriptionGuard>} />
        <Route path="/beetel/:sessionId" element={<SubscriptionGuard><BeetelAgentPage /></SubscriptionGuard>} />
        <Route path="/notifyhub" element={<Navigate to="/notifyhub/channels" replace />} />
        <Route path="/notifyhub/:tab" element={<SubscriptionGuard><NotifyHubPage /></SubscriptionGuard>} />

        {/* Admin settings */}
        <Route path="/settings/org" element={<SubscriptionGuard><OrgSettingsPage /></SubscriptionGuard>} />
        <Route path="/settings/members" element={<SubscriptionGuard><ProtectedRoute anyOf={['org:manage_members', 'org:manage_invites']}><MembersPage /></ProtectedRoute></SubscriptionGuard>} />
        <Route path="/settings/roles" element={<SubscriptionGuard><ProtectedRoute permission="org:manage_roles"><RolesPage /></ProtectedRoute></SubscriptionGuard>} />
        <Route path="/settings/api-keys" element={<SubscriptionGuard><OrgApiKeysPage /></SubscriptionGuard>} />
        <Route path="/profile" element={<UserProfile />} />

        {/* Error pages */}
        <Route path="/403" element={<ForbiddenPage />} />
        <Route path="/404" element={<NotFoundPage />} />
        <Route path="/500" element={<ServerErrorPage />} />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  </div>
);

export default AppRoutes;
