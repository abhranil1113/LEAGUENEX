import type { AxiosInstance } from 'axios';
import { createAuthApi } from './modules/auth.api';
import { createIdentityApi } from './modules/identity.api';
import { createOrganizationSportApi } from './modules/organizationSport.api';
import { createLeagueApi } from './modules/league.api';
import { createClubTeamApi } from './modules/clubTeam.api';
import { createAthleteApi } from './modules/athlete.api';
import { createRegistrationContractTransferApi } from './modules/registrationContractTransfer.api';
import { createCompetitionVenueFixtureApi } from './modules/competitionVenueFixture.api';
import { createMatchStandingsApi } from './modules/matchStandings.api';
import { createDisciplineNotificationAnalyticsApi } from './modules/disciplineNotificationAnalytics.api';
import { createOperationsApi } from './modules/operations.api';
import { createExpansionApi } from './modules/expansion.api';
import { createPlatformApi } from './modules/platform.api';
import { createIntelligenceApi } from './modules/intelligence.api';
import { createCommunicationLiveApi } from './modules/communicationLive.api';
import { createPerformanceApi } from './modules/performance.api';
import { createFanPortalApi } from './modules/fanPortal.api';
import { createAdvancedModulesApi } from './modules/advancedModules.api';
import { createFanEngagementApi } from './modules/fanEngagement.api';
import { createSupportMonitoringApi } from './modules/supportMonitoring.api';
import { createOps11Api } from './modules/ops11.api';

export function createLeaguenexApi(http: AxiosInstance) {
  return {
    auth: createAuthApi(http),
    identity: createIdentityApi(http),
    orgSport: createOrganizationSportApi(http),
    league: createLeagueApi(http),
    clubTeam: createClubTeamApi(http),
    athlete: createAthleteApi(http),
    regContractTransfer: createRegistrationContractTransferApi(http),
    compVenueFixture: createCompetitionVenueFixtureApi(http),
    matchStandings: createMatchStandingsApi(http),
    disciplineNotifyAnalytics: createDisciplineNotificationAnalyticsApi(http),
    ops: createOperationsApi(http),
    expansions: createExpansionApi(http),
    platform: createPlatformApi(http),
    intelligence: createIntelligenceApi(http),
    commLive: createCommunicationLiveApi(http),
    performance: createPerformanceApi(http),
    fanPortal: createFanPortalApi(http),
    advanced: createAdvancedModulesApi(http),
    fanEngagement: createFanEngagementApi(http),
    support: createSupportMonitoringApi(http),
    ops11: createOps11Api(http),
  };
}

export type LeaguenexApi = ReturnType<typeof createLeaguenexApi>;
