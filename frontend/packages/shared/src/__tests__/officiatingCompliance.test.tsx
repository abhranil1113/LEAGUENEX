import React from 'react';
import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { OfficiatingCompliancePage } from '../pages/OfficiatingCompliancePage';

const mockGet = vi.fn();
const mockPost = vi.fn();
const mockPut = vi.fn();
const mockPatch = vi.fn();

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => ({
    api: {
      http: {
        get: mockGet,
        post: mockPost,
        put: mockPut,
        patch: mockPatch,
      },
    },
  }),
}));

describe('OfficiatingCompliancePage', () => {
  it('submits conflict declaration in REFEREE mode without showing admin controls', async () => {
    mockPost.mockResolvedValueOnce({ data: { data: { id: 'c1', reviewStatus: 'PENDING' } } });

    render(<OfficiatingCompliancePage mode="REFEREE" />);
    expect(screen.queryByText('Load Conflicts')).toBeNull();

    fireEvent.change(screen.getByPlaceholderText('League ID (UUID)'), { target: { value: 'league-1' } });
    fireEvent.change(screen.getByPlaceholderText('Conflict description'), { target: { value: 'Former club player' } });
    fireEvent.click(screen.getByText('Declare Conflict'));

    await waitFor(() => {
      expect(screen.getByText('Conflict declaration submitted.')).toBeTruthy();
    });
  });

  it('loads referee recommendations in LEAGUE_ADMIN mode', async () => {
    mockGet.mockResolvedValueOnce({
      data: { data: [{ refereeUserId: 'r1', name: 'Alex Ref', score: 100, eligible: true, explanation: 'Eligible' }] },
    });

    render(<OfficiatingCompliancePage mode="LEAGUE_ADMIN" />);
    fireEvent.change(screen.getByPlaceholderText('League ID (UUID)'), { target: { value: 'league-1' } });
    fireEvent.change(screen.getByPlaceholderText('Match ID (UUID)'), { target: { value: 'match-1' } });
    fireEvent.click(screen.getByText('Get Referee Recommendations'));

    await waitFor(() => {
      expect(screen.getByText('Alex Ref')).toBeTruthy();
    });
  });
});
