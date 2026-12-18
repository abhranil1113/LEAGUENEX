import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { SchedulerAutomationPage } from '../pages/SchedulerAutomationPage';

const mockUseAuth = vi.fn();

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => mockUseAuth(),
}));

function buildMockApi() {
  return {
    disciplineNotifyAnalytics: {
      getMyUpcomingSchedule: vi.fn().mockResolvedValue([
        { aggregate_type: 'FIXTURE', aggregate_id: 'f-1', job_type: 'MATCH_FIXTURE', event_start_at: '2026-12-20T15:00:00Z', payload: { eventTitle: 'Lions vs Tigers' } },
      ]),
      getMyUpcomingReminders: vi.fn().mockResolvedValue([
        { id: 'r-1', job_type: 'MATCH_FIXTURE', reminder_label: '1 hour', scheduled_at: '2026-12-20T14:00:00Z', status: 'PENDING' },
      ]),
      getNotificationPreferences: vi.fn().mockResolvedValue({
        timezone: 'Asia/Kolkata',
        notification_in_app: true,
        notification_email: true,
        notification_push: false,
        notification_sms: false,
      }),
      getSchedulerSummary: vi.fn().mockResolvedValue({ total: 12, pending: 5, processing: 1, completed: 4, failed: 1, cancelled: 1 }),
      listScheduledJobs: vi.fn().mockResolvedValue({
        items: [{ id: 'j-1', job_type: 'MATCH_FIXTURE', reminder_label: '1 hour', scheduled_at: '2026-12-20T14:00:00Z', status: 'FAILED', last_error: 'SMTP timeout' }],
        total: 1,
      }),
      listReminderRules: vi.fn().mockResolvedValue([{ id: 'rule-1', event_type: 'MATCH_FIXTURE', reminder_label: '24 hours', enabled: true }]),
      listNotificationTemplates: vi.fn().mockResolvedValue([{ id: 'tpl-1', event_type: 'MATCH_FIXTURE', title_template: 'Upcoming Match Reminder', deep_link_template: '/matches' }]),
      getSchedulerChannels: vi.fn().mockResolvedValue({ IN_APP: true, EMAIL: false, PUSH: false, SMS: false }),
    },
  };
}

describe('SchedulerAutomationPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('renders central scheduler dashboard for Super Admin', async () => {
    mockUseAuth.mockReturnValue({
      api: buildMockApi(),
      hasPermission: (p: string) => p === 'IDENTITY_MANAGE' || p === 'LEAGUE_READ',
    });

    render(
      <MemoryRouter>
        <SchedulerAutomationPage />
      </MemoryRouter>,
    );

    await waitFor(() => expect(screen.getByText('Total Jobs')).toBeTruthy());
    expect(screen.getByText('Scheduled Jobs (1)')).toBeTruthy();
    expect(screen.getByText('Reminder Rules (1)')).toBeTruthy();
    expect(screen.getByText('Notification Templates (1)')).toBeTruthy();
    expect(screen.getByText('Retry')).toBeTruthy();
  });

  it('renders personal schedule and preferences without admin controls for Athlete', async () => {
    mockUseAuth.mockReturnValue({
      api: buildMockApi(),
      hasPermission: () => false,
    });

    render(
      <MemoryRouter>
        <SchedulerAutomationPage />
      </MemoryRouter>,
    );

    await waitFor(() => expect(screen.getByText('My Upcoming Schedule (1)')).toBeTruthy());
    expect(screen.getByText('My Upcoming Reminders (1)')).toBeTruthy();
    expect(screen.getByText('Notification & Timezone Preferences')).toBeTruthy();
    expect(screen.queryByText('Total Jobs')).toBeNull();
  });

  it('displays error alert when scheduler API fails', async () => {
    const api = buildMockApi();
    api.disciplineNotifyAnalytics.getMyUpcomingSchedule = vi.fn().mockRejectedValue(new Error('Scheduler unavailable'));
    mockUseAuth.mockReturnValue({
      api,
      hasPermission: () => false,
    });

    render(
      <MemoryRouter>
        <SchedulerAutomationPage />
      </MemoryRouter>,
    );

    await waitFor(() => expect(screen.getByText('Scheduler unavailable')).toBeTruthy());
  });
});
