import React, { act } from 'react';
import { createRoot } from 'react-dom/client';
import { MemoryRouter } from 'react-router-dom';
import StatusPage from './StatusPage';
import * as statusApi from '../services/statusApi';

global.IS_REACT_ACT_ENVIRONMENT = true;

jest.mock('../services/statusApi');

const MOCK_SERVICES = [
  { group: 'app', name: 'gateway-service', port: 8080, status: 'running', uptime: '2h 14m', cpu: 12, mem: 42, memLabel: '210 MB' },
  { group: 'app', name: 'ai-service', port: 8089, status: 'crashed', uptime: 'Exited (137)', cpu: 0, mem: 0, memLabel: '—' },
  { group: 'app', name: 'payment-service', port: 8087, status: 'stopped', uptime: 'Exited (0)', cpu: 0, mem: 0, memLabel: '—' },
  { group: 'infra', name: 'postgres', port: 5432, status: 'running', uptime: '2h 15m', cpu: 8, mem: 28, memLabel: '145 MB' },
];

const MOCK_LOGS = [
  '2026-12-20T10:48:12.104Z INFO 1 --- [main] Started successfully',
  '2026-12-20T10:49:45.882Z ERROR 1 --- [executor-2] Failed to connect',
];

describe('StatusPage', () => {
  let container = null;
  let root = null;

  beforeEach(() => {
    jest.clearAllMocks();
    statusApi.getServices.mockResolvedValue(MOCK_SERVICES);
    statusApi.getServicesStreamUrl.mockReturnValue('/api/v1/status/services/stream');
    statusApi.getLogs.mockResolvedValue(MOCK_LOGS);
    statusApi.getLogsStreamUrl.mockReturnValue('/api/v1/status/services/ai-service/logs/stream');
    statusApi.restartService = jest.fn().mockResolvedValue({ status: 'starting' });

    container = document.createElement('div');
    document.body.appendChild(container);
    root = createRoot(container);
  });

  afterEach(() => {
    act(() => root.unmount());
    container.remove();
    container = null;
  });

  const renderPage = async () => {
    await act(async () => {
      root.render(<MemoryRouter><StatusPage /></MemoryRouter>);
    });
  };

  test('renders health banner, KPI grid, and service sections', async () => {
    await renderPage();

    const banner = container.querySelector('[data-testid="health-banner"]');
    expect(banner).not.toBeNull();
    expect(banner.textContent).toContain('Partial Degradation');
    expect(container.querySelector('[data-testid="status-kpi-grid"]')).not.toBeNull();
    expect(container.querySelector('[data-testid="service-card-gateway-service"]')).not.toBeNull();
    expect(container.querySelector('[data-testid="service-card-ai-service"]')).not.toBeNull();
    expect(container.querySelector('[data-testid="service-card-postgres"]')).not.toBeNull();
  });

  test('filters services by status pill and search input', async () => {
    await renderPage();

    const buttons = Array.from(container.querySelectorAll('button'));
    const crashedBtn = buttons.find((b) => b.textContent.trim() === 'Crashed');
    await act(async () => {
      crashedBtn.click();
    });

    expect(container.querySelector('[data-testid="service-card-ai-service"]')).not.toBeNull();
    expect(container.querySelector('[data-testid="service-card-gateway-service"]')).toBeNull();

    const allBtn = buttons.find((b) => b.textContent.startsWith('All ('));
    await act(async () => {
      allBtn.click();
    });

    const searchInput = container.querySelector('input[placeholder="Search microservice..."]');
    await act(async () => {
      const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
      setter.call(searchInput, 'postgres');
      searchInput.dispatchEvent(new Event('input', { bubbles: true }));
    });

    expect(container.querySelector('[data-testid="service-card-postgres"]')).not.toBeNull();
    expect(container.querySelector('[data-testid="service-card-ai-service"]')).toBeNull();
  });

  test('opens logs drawer and filters logs by level', async () => {
    await renderPage();

    const buttons = Array.from(container.querySelectorAll('button'));
    const inspectBtn = buttons.find((b) => b.textContent.includes('Inspect Crashed Logs'));
    await act(async () => {
      inspectBtn.click();
    });

    const drawer = container.querySelector('[data-testid="status-logs-drawer"]');
    expect(drawer).not.toBeNull();
    expect(drawer.textContent).toContain('Started successfully');
    expect(drawer.textContent).toContain('Failed to connect');

    const select = drawer.querySelector('select[aria-label="Log level filter"]');
    await act(async () => {
      const setter = Object.getOwnPropertyDescriptor(window.HTMLSelectElement.prototype, 'value').set;
      setter.call(select, 'ERROR');
      select.dispatchEvent(new Event('change', { bubbles: true }));
    });

    expect(drawer.textContent).not.toContain('Started successfully');
    expect(drawer.textContent).toContain('Failed to connect');

    const closeBtn = Array.from(drawer.querySelectorAll('button')).find((b) =>
      b.textContent.includes('Close')
    );
    await act(async () => {
      closeBtn.click();
    });

    expect(container.querySelector('[data-testid="status-logs-drawer"]')).toBeNull();
  });

  test('service cards render Inspect button instead of View Logs', async () => {
    await renderPage();

    const gatewayCard = container.querySelector('[data-testid="service-card-gateway-service"]');
    expect(gatewayCard).not.toBeNull();
    const cardButtons = Array.from(gatewayCard.querySelectorAll('button'));
    expect(cardButtons.some((b) => b.textContent.trim() === 'Inspect')).toBe(true);
    expect(cardButtons.some((b) => b.textContent.includes('View Logs'))).toBe(false);
  });

  test('clicking Inspect on a crashed service opens StatusLogsDrawer with Restart button and calls restartService', async () => {
    window.localStorage.setItem('ds_access_token', 'test-token');
    await renderPage();

    const aiCard = container.querySelector('[data-testid="service-card-ai-service"]');
    expect(aiCard).not.toBeNull();
    const inspectBtn = Array.from(aiCard.querySelectorAll('button')).find(
      (b) => b.textContent.trim() === 'Inspect'
    );
    expect(inspectBtn).not.toBeUndefined();

    await act(async () => {
      inspectBtn.click();
    });

    const drawer = container.querySelector('[data-testid="status-logs-drawer"]');
    expect(drawer).not.toBeNull();

    const restartBtn = Array.from(drawer.querySelectorAll('button')).find((b) =>
      b.textContent.includes('Restart')
    );
    expect(restartBtn).not.toBeUndefined();

    await act(async () => {
      restartBtn.click();
    });

    expect(statusApi.restartService).toHaveBeenCalledWith('ai-service');
  });

  test('real-time SSE updates (starting -> running, and stopped) update the UI without page refresh', async () => {
    const instances = [];
    const OriginalEventSource = global.EventSource;
    global.EventSource = jest.fn((url) => {
      const es = {
        url,
        onmessage: null,
        onerror: null,
        close: jest.fn(),
      };
      instances.push(es);
      return es;
    });

    try {
      await renderPage();

      const streamEs = instances.find((es) => es.url === '/api/v1/status/services/stream');
      expect(streamEs).toBeDefined();

      // Transition ai-service to starting
      await act(async () => {
        streamEs.onmessage({
          data: JSON.stringify(
            MOCK_SERVICES.map((s) =>
              s.name === 'ai-service' ? { ...s, status: 'starting', uptime: '0m' } : s
            )
          ),
        });
      });

      let aiCard = container.querySelector('[data-testid="service-card-ai-service"]');
      expect(aiCard.textContent.toLowerCase()).toContain('starting');

      // Transition ai-service to running, and gateway-service to stopped
      await act(async () => {
        streamEs.onmessage({
          data: JSON.stringify(
            MOCK_SERVICES.map((s) => {
              if (s.name === 'ai-service') return { ...s, status: 'running', uptime: '1m' };
              if (s.name === 'gateway-service') return { ...s, status: 'stopped', uptime: 'Exited (0)' };
              return s;
            })
          ),
        });
      });

      aiCard = container.querySelector('[data-testid="service-card-ai-service"]');
      const gatewayCard = container.querySelector('[data-testid="service-card-gateway-service"]');
      expect(aiCard.textContent.toLowerCase()).toContain('running');
      expect(gatewayCard.textContent.toLowerCase()).toContain('stopped');
    } finally {
      global.EventSource = OriginalEventSource;
    }
  });
});
