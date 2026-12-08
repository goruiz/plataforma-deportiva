package com.platform.backend.modules.matches.application.services;

import com.platform.backend.modules.events.domain.entities.EventFormatsEntity;
import com.platform.backend.modules.events.domain.entities.EventsEntity;
import com.platform.backend.modules.events.domain.enums.EventStatus;
import com.platform.backend.modules.events.domain.irepositories.IEventRepository;
import com.platform.backend.modules.matches.application.engine.ChampionshipProgress;
import com.platform.backend.modules.matches.application.engine.ChampionshipRules;
import com.platform.backend.modules.matches.application.engine.MatchRef;
import com.platform.backend.modules.matches.application.engine.TeamRef;
import com.platform.backend.modules.matches.application.iservices.IEventCompletionService;
import com.platform.backend.modules.matches.domain.enums.ChampionshipAction;
import com.platform.backend.modules.matches.domain.irepositories.IMatchRepository;
import com.platform.backend.modules.teams.domain.irepositories.ITeamsEventsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EventCompletionService implements IEventCompletionService {

    private final IEventRepository eventRepository;
    private final ITeamsEventsRepository teamsEventsRepository;
    private final IMatchRepository matchRepository;

    @Override
    @Transactional
    public void finishEventIfChampionshipIsOver(UUID eventId) {
        eventRepository.findActiveById(eventId)
                .filter(event -> !isClosed(event))
                .filter(this::hasFinishedChampionship)
                .ifPresent(this::markAsFinished);
    }

    private boolean isClosed(EventsEntity event) {
        return EventStatus.parse(event.getStatus()).map(EventStatus::isClosed).orElse(false);
    }

    /** Only the format's rules say what "over" means; an event without them has no championship to finish. */
    private boolean hasFinishedChampionship(EventsEntity event) {
        EventFormatsEntity format = event.getEventFormat();
        if (format == null || format.getStructure() == null) {
            return false;
        }
        List<TeamRef> teams = teamsEventsRepository.findAllActiveByEventId(event.getId()).stream()
                .map(ChampionshipService::toTeamRef)
                .toList();
        List<MatchRef> matches = matchRepository.findAllActiveByEventId(event.getId()).stream()
                .map(ChampionshipService::toMatchRef)
                .toList();
        ChampionshipProgress progress = ChampionshipProgress.of(ChampionshipRules.of(format), teams, matches);
        return !matches.isEmpty() && progress.nextStep().action() == ChampionshipAction.FINISHED;
    }

    private void markAsFinished(EventsEntity event) {
        event.setStatus(EventStatus.FINISHED.name());
        eventRepository.save(event);
    }
}
