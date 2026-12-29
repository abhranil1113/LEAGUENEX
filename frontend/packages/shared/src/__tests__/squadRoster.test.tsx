import React from 'react';
import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { SquadRosterPage } from '../pages/SquadRosterPage';

const mockGet = vi.fn();
const mockPost = vi.fn();

vi.mock('../auth/AuthContext', () => ({
  useAuth: () => ({
    api: {
      http: {
        get: mockGet,
        post: mockPost,
      },
    },
  }),
}));

describe('SquadRosterPage', () => {
  it('validates squad and displays registered count and status', async () => {
    mockGet
      .mockResolvedValueOnce({ data: { data: { registeredCount: 15, minSquadSize: 11, maxSquadSize: 25, valid: true } } })
      .mockResolvedValueOnce({ data: { data: [] } });

    render(<SquadRosterPage />);
    fireEvent.change(screen.getByPlaceholderText('Team ID (UUID)'), { target: { value: 'team-1' } });
    fireEvent.change(screen.getByPlaceholderText('Competition ID (UUID)'), { target: { value: 'comp-1' } });
    fireEvent.click(screen.getByText('Validate Squad'));

    await waitFor(() => {
      expect(screen.getByText('VALID')).toBeTruthy();
    });
  });

  it('displays API error when validation fails', async () => {
    mockGet.mockRejectedValueOnce({ response: { data: { message: 'Forbidden' } } });

    render(<SquadRosterPage />);
    fireEvent.change(screen.getByPlaceholderText('Team ID (UUID)'), { target: { value: 'team-2' } });
    fireEvent.change(screen.getByPlaceholderText('Competition ID (UUID)'), { target: { value: 'comp-2' } });
    fireEvent.click(screen.getByText('Validate Squad'));

    await waitFor(() => {
      expect(screen.getByText('Forbidden')).toBeTruthy();
    });
  });
});
