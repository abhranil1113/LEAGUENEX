import { Client, IMessage, StompSubscription } from '@stomp/stompjs';
import SockJS from 'sockjs-client';
import { resolveApiBaseUrl } from '../api/http';

export interface LiveMatchEventPayload {
  eventType: string;
  periodLabel?: string;
  elapsedSeconds?: number;
  teamId?: string;
  athleteId?: string;
  relatedAthleteId?: string;
  eventData?: string;
  idempotencyKey?: string;
}

export class LeaguenexStompClient {
  private client: Client | null = null;

  connect(
    getAccessToken: () => string | null,
    onConnect?: () => void,
    onError?: (message: string) => void
  ): void {
    if (this.client?.active) {
      return;
    }
    const baseUrl = resolveApiBaseUrl();
    const token = getAccessToken();

    this.client = new Client({
      webSocketFactory: () => new SockJS(`${baseUrl}/ws`),
      connectHeaders: token ? { Authorization: `Bearer ${token}` } : {},
      reconnectDelay: 5000,
      beforeConnect: () => {
        const freshToken = getAccessToken();
        if (this.client && freshToken) {
          this.client.connectHeaders = { Authorization: `Bearer ${freshToken}` };
        }
      },
      onConnect: () => {
        onConnect?.();
      },
      onStompError: (frame) => {
        onError?.(frame.headers['message'] || 'WebSocket STOMP error');
      },
      onWebSocketError: () => {
        onError?.('WebSocket transport connection error');
      },
    });
    this.client.activate();
  }

  subscribeJson<T = Record<string, unknown>>(
    destination: string,
    handler: (payload: T) => void
  ): (() => void) {
    if (!this.client || !this.client.connected) {
      return () => undefined;
    }
    const sub: StompSubscription = this.client.subscribe(destination, (msg: IMessage) => {
      try {
        handler(JSON.parse(msg.body) as T);
      } catch {
        // Ignore non-JSON frame
      }
    });
    return () => sub.unsubscribe();
  }

  subscribeMatch(matchId: string, handler: (payload: Record<string, unknown>) => void) {
    return this.subscribeJson(`/topic/matches/${matchId}`, handler);
  }

  subscribeCompetitionStandings(competitionId: string, handler: (payload: Record<string, unknown>) => void) {
    return this.subscribeJson(`/topic/competitions/${competitionId}/standings`, handler);
  }

  subscribeLeagueAnnouncements(leagueId: string, handler: (payload: Record<string, unknown>) => void) {
    return this.subscribeJson(`/topic/leagues/${leagueId}/announcements`, handler);
  }

  subscribeUserNotifications(handler: (payload: Record<string, unknown>) => void) {
    return this.subscribeJson('/user/queue/notifications', handler);
  }

  subscribeUserTransfers(handler: (payload: Record<string, unknown>) => void) {
    return this.subscribeJson('/user/queue/transfers', handler);
  }

  publishMatchEvent(matchId: string, payload: LiveMatchEventPayload) {
    if (!this.client?.connected) {
      throw new Error('WebSocket is not connected');
    }
    this.client.publish({
      destination: `/app/matches/${matchId}/events`,
      body: JSON.stringify(payload),
    });
  }

  publishMatchPing(matchId: string) {
    if (!this.client?.connected) {
      return;
    }
    this.client.publish({
      destination: `/app/matches/${matchId}/ping`,
      body: '{}',
    });
  }

  disconnect() {
    this.client?.deactivate();
    this.client = null;
  }
}
