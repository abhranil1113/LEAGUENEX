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

interface PendingSubscription {
  destination: string;
  handler: (payload: unknown) => void;
  activeSub?: StompSubscription;
}

export class LeaguenexStompClient {
  private client: Client | null = null;
  private subscriptions = new Map<number, PendingSubscription>();
  private nextSubId = 1;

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
        for (const entry of this.subscriptions.values()) {
          this.activateSubscription(entry);
        }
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

  private activateSubscription(entry: PendingSubscription) {
    if (!this.client?.connected) return;
    entry.activeSub?.unsubscribe();
    entry.activeSub = this.client.subscribe(entry.destination, (msg: IMessage) => {
      try {
        entry.handler(JSON.parse(msg.body));
      } catch {
        // Ignore non-JSON frame
      }
    });
  }

  subscribeJson<T = Record<string, unknown>>(
    destination: string,
    handler: (payload: T) => void
  ): (() => void) {
    const id = this.nextSubId++;
    const entry: PendingSubscription = {
      destination,
      handler: (payload) => handler(payload as T),
    };
    this.subscriptions.set(id, entry);
    if (this.client?.connected) {
      this.activateSubscription(entry);
    }
    return () => {
      entry.activeSub?.unsubscribe();
      this.subscriptions.delete(id);
    };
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
    for (const entry of this.subscriptions.values()) {
      entry.activeSub?.unsubscribe();
      entry.activeSub = undefined;
    }
    this.client?.deactivate();
    this.client = null;
  }
}
