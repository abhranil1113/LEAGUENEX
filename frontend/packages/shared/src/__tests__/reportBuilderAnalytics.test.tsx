import React from 'react';
import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { ReportBuilderPage } from '../pages/ReportBuilderPage';

const mockGet = vi.fn();
const mockPost = vi.fn();

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => ({
    api: {
      http: {
        get: mockGet,
        post: mockPost,
      },
      reportBuilder: {
        listDatasets: vi.fn().mockResolvedValue([]),
        listReports: vi.fn().mockResolvedValue([]),
      },
    },
  }),
}));

describe('ReportBuilderPage Analytics', () => {
  it('displays insufficient data state for attendance forecast', async () => {
    mockGet.mockResolvedValueOnce({ data: { data: { insufficientData: true, sampleSize: 1 } } });

    render(<ReportBuilderPage />);
    fireEvent.change(screen.getByPlaceholderText('Venue ID (UUID)'), { target: { value: 'v1' } });
    fireEvent.click(screen.getByText('Forecast'));

    await waitFor(() => {
      expect(screen.getByText(/Insufficient historical data/i)).toBeTruthy();
    });
  });

  it('displays club comparison and empty anomaly state', async () => {
    mockPost.mockResolvedValueOnce({
      data: { data: { clubs: [{ club_id: 'c1', club_name: 'FC Alpha', played: 10, won: 7, drawn: 2, lost: 1, points: 23 }] } },
    });
    mockGet.mockResolvedValueOnce({ data: { data: [] } });

    render(<ReportBuilderPage />);
    fireEvent.change(screen.getByPlaceholderText('Club IDs (comma-separated UUIDs)'), { target: { value: 'c1' } });
    fireEvent.click(screen.getByText('Compare'));
    fireEvent.change(screen.getByPlaceholderText('League ID (UUID)'), { target: { value: 'l1' } });
    fireEvent.click(screen.getByText('Scan'));

    await waitFor(() => {
      expect(screen.getByText('FC Alpha')).toBeTruthy();
      expect(screen.getByText('No anomalies detected.')).toBeTruthy();
    });
  });
});
