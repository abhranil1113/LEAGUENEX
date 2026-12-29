import React from 'react';
import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { ClubOperationsPage } from '../pages/ClubOperationsPage';

const mockGet = vi.fn();
const mockPost = vi.fn();
const mockPatch = vi.fn();

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => ({
    api: {
      http: {
        get: mockGet,
        post: mockPost,
        patch: mockPatch,
      },
    },
  }),
}));

describe('ClubOperationsPage', () => {
  it('loads staff, compliance documents, and financial summary in CLUB_ADMIN mode', async () => {
    mockGet
      .mockResolvedValueOnce({ data: { data: [{ id: 'd1', document_title: 'Club License', category: 'LEGAL', verification_status: 'PENDING' }] } })
      .mockResolvedValueOnce({ data: { data: [{ id: 's1', full_name: 'Jane Doe', designation: 'Manager', department: 'ADMIN' }] } })
      .mockResolvedValueOnce({ data: { data: { total_income: 5000, total_expenses: 2000, total_entries: 4 } } });

    render(<ClubOperationsPage mode="CLUB_ADMIN" />);
    fireEvent.change(screen.getByPlaceholderText('Club ID (UUID)'), { target: { value: 'club-1' } });
    fireEvent.click(screen.getByText('Load Club Data'));

    await waitFor(() => {
      expect(screen.getByText('Club License')).toBeTruthy();
      expect(screen.getByText('Jane Doe')).toBeTruthy();
    });
  });

  it('shows Verify/Reject buttons for PENDING documents in LEAGUE_ADMIN mode', async () => {
    mockGet.mockResolvedValueOnce({
      data: { data: [{ id: 'd1', document_title: 'Club License', category: 'LEGAL', verification_status: 'PENDING' }] },
    });

    render(<ClubOperationsPage mode="LEAGUE_ADMIN" />);
    fireEvent.change(screen.getByPlaceholderText('Club ID (UUID)'), { target: { value: 'club-1' } });
    fireEvent.click(screen.getByText('Load Club Data'));

    await waitFor(() => {
      expect(screen.getByText('Verify')).toBeTruthy();
      expect(screen.getByText('Reject')).toBeTruthy();
    });
  });
});
