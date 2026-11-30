package io.gymcrm.workload.service;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import io.gymcrm.workload.model.ActionType;
import io.gymcrm.workload.model.TrainerWorkload;
import io.gymcrm.workload.repository.TrainerWorkloadRepository;
import io.gymcrm.workload.support.LogCapture;
import io.gymcrm.workload.web.logging.TransactionId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.OptimisticLockingFailureException;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static io.gymcrm.workload.model.ActionType.ADD;
import static io.gymcrm.workload.model.ActionType.DELETE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The service with a mocked repository: which documents it looks up, creates and saves. */
@ExtendWith(MockitoExtension.class)
class TrainerWorkloadServiceImplTest {

    private static final YearMonth NOV_2026 = YearMonth.of(2026, 11);

    @Mock
    private TrainerWorkloadRepository repository;

    private TrainerWorkloadServiceImpl service() {
        return new TrainerWorkloadServiceImpl(repository);
    }

    private static WorkloadUpdate anna(String date, int minutes, ActionType action) {
        return new WorkloadUpdate("Anna.Lee", "Anna", "Lee", true, LocalDate.parse(date), minutes, action);
    }

    private static TrainerWorkload annaWith(YearMonth month, int minutes) {
        TrainerWorkload workload = new TrainerWorkload("Anna.Lee", "Anna", "Lee", true);
        workload.addMinutes(month, minutes);
        return workload;
    }

    /** What was passed to save; save returns it unchanged, as MongoDB would (apart from id and version). */
    private TrainerWorkload saved() {
        ArgumentCaptor<TrainerWorkload> captor = ArgumentCaptor.forClass(TrainerWorkload.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    private void saveReturnsItsArgument() {
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void addForANewTrainerCreatesTheDocumentWithTheTrainingsYearAndMonth() {
        when(repository.findByTrainerUsername("Anna.Lee")).thenReturn(Optional.empty());
        saveReturnsItsArgument();

        service().apply(anna("2026-11-20", 60, ADD));

        TrainerWorkload created = saved();
        assertEquals("Anna.Lee", created.getTrainerUsername());
        assertEquals("Anna", created.getTrainerFirstName());
        assertEquals("Lee", created.getTrainerLastName());
        assertTrue(created.getTrainerStatus());
        assertEquals(1, created.getYears().size());
        assertEquals(2026, created.getYears().get(0).getYear());
        assertEquals(11, created.getYears().get(0).getMonths().get(0).getMonth());
        assertEquals(60, created.getYears().get(0).getMonths().get(0).getTrainingsSummaryDuration());
    }

    @Test
    void addForAKnownTrainerAddsTheDurationToTheMonthsSummary() {
        TrainerWorkload existing = annaWith(NOV_2026, 60);
        when(repository.findByTrainerUsername("Anna.Lee")).thenReturn(Optional.of(existing));
        saveReturnsItsArgument();

        service().apply(anna("2026-11-03", 45, ADD));

        TrainerWorkload updated = saved();
        assertSame(existing, updated, "the found document is updated, not replaced by a new one");
        assertEquals(105, updated.minutesIn(NOV_2026));
    }

    @Test
    void addForAKnownTrainerInANewMonthAddsTheMonth() {
        when(repository.findByTrainerUsername("Anna.Lee")).thenReturn(Optional.of(annaWith(NOV_2026, 60)));
        saveReturnsItsArgument();

        service().apply(anna("2027-01-10", 30, ADD));

        TrainerWorkload updated = saved();
        assertEquals(60, updated.minutesIn(NOV_2026));
        assertEquals(30, updated.minutesIn(YearMonth.of(2027, 1)));
        assertEquals(List.of(2026, 2027), updated.getYears().stream().map(year -> year.getYear()).toList());
    }

    @Test
    void looksUpByUsernameBeforeSaving() {
        when(repository.findByTrainerUsername("Anna.Lee")).thenReturn(Optional.empty());
        saveReturnsItsArgument();

        service().apply(anna("2026-11-20", 60, ADD));

        InOrder order = inOrder(repository);
        order.verify(repository).findByTrainerUsername("Anna.Lee");
        order.verify(repository).save(any());
    }

    @Test
    void latestEventUpdatesNameAndStatus() {
        when(repository.findByTrainerUsername("Anna.Lee")).thenReturn(Optional.of(annaWith(NOV_2026, 60)));
        saveReturnsItsArgument();

        service().apply(new WorkloadUpdate("Anna.Lee", "Annie", "Leigh", false, LocalDate.parse("2026-12-01"), 15, ADD));

        TrainerWorkload updated = saved();
        assertEquals("Annie", updated.getTrainerFirstName());
        assertEquals("Leigh", updated.getTrainerLastName());
        assertFalse(updated.getTrainerStatus());
    }

    @Test
    void deleteSubtractsTheDurationFromTheMonthsSummary() {
        when(repository.findByTrainerUsername("Anna.Lee")).thenReturn(Optional.of(annaWith(NOV_2026, 105)));
        saveReturnsItsArgument();

        service().apply(anna("2026-11-20", 45, DELETE));

        assertEquals(60, saved().minutesIn(NOV_2026));
    }

    @Test
    void deleteOfTheLastTrainingKeepsTheTrainerWithoutMonths() {
        when(repository.findByTrainerUsername("Anna.Lee")).thenReturn(Optional.of(annaWith(NOV_2026, 60)));
        saveReturnsItsArgument();

        service().apply(anna("2026-11-03", 60, DELETE));

        assertTrue(saved().getYears().isEmpty());
    }

    @Test
    void deleteNeverGoesBelowZeroAndWarns() {
        when(repository.findByTrainerUsername("Anna.Lee")).thenReturn(Optional.of(annaWith(NOV_2026, 30)));
        saveReturnsItsArgument();

        try (LogCapture logs = new LogCapture(TrainerWorkloadServiceImpl.class.getName())) {
            service().apply(anna("2026-11-03", 60, DELETE));

            assertEquals(0, saved().minutesIn(NOV_2026));
            assertTrue(logs.messages().contains("Trainer Anna.Lee had only 30 of 60 min in 2026-11 to delete"),
                    logs.messages().toString());
        }
    }

    @Test
    void deleteForAnUnknownTrainerSavesNothing() {
        when(repository.findByTrainerUsername("Anna.Lee")).thenReturn(Optional.empty());

        service().apply(anna("2026-11-03", 60, DELETE));

        verify(repository, never()).save(any());
    }

    @Test
    void saveConflictIsPassedOnSoTheMessageIsRetried() {
        when(repository.findByTrainerUsername("Anna.Lee")).thenReturn(Optional.of(annaWith(NOV_2026, 60)));
        OptimisticLockingFailureException conflict = new OptimisticLockingFailureException("changed meanwhile");
        when(repository.save(any())).thenThrow(conflict);

        assertSame(conflict, assertThrows(OptimisticLockingFailureException.class,
                () -> service().apply(anna("2026-11-03", 45, ADD))));
    }

    @Test
    void logsEachStepWithTheTransactionId() {
        when(repository.findByTrainerUsername("Anna.Lee")).thenReturn(Optional.of(annaWith(NOV_2026, 60)));
        saveReturnsItsArgument();
        MDC.put(TransactionId.MDC_KEY, "tx-from-gym-crm");
        Logger logger = (Logger) LoggerFactory.getLogger(TrainerWorkloadServiceImpl.class);
        Level level = logger.getLevel();
        logger.setLevel(Level.DEBUG);

        try (LogCapture logs = new LogCapture(TrainerWorkloadServiceImpl.class.getName())) {
            service().apply(anna("2026-11-03", 45, ADD));

            assertEquals(List.of(
                    "Processing ADD of 45 min for trainer Anna.Lee in 2026-11",
                    "Looked up the training summary of trainer Anna.Lee: found, version null",
                    "Saved the training summary of trainer Anna.Lee, version null",
                    "Trainer Anna.Lee, 2026-11: 60 + 45 = 105 min"), logs.messages());
            assertTrue(logs.events().stream()
                    .allMatch(event -> "tx-from-gym-crm".equals(event.getMDCPropertyMap().get(TransactionId.MDC_KEY))));
        } finally {
            MDC.clear();
            logger.setLevel(level);
        }
    }

    @Test
    void getWorkloadAndMinutes() {
        when(repository.findByTrainerUsername("Anna.Lee")).thenReturn(Optional.of(annaWith(NOV_2026, 60)));

        assertEquals("Anna.Lee", service().getWorkload("Anna.Lee").getTrainerUsername());
        assertEquals(60, service().getMinutes("Anna.Lee", NOV_2026));
        assertEquals(0, service().getMinutes("Anna.Lee", YearMonth.of(2026, 12)));
    }

    @Test
    void unknownTrainer() {
        when(repository.findByTrainerUsername("Nobody")).thenReturn(Optional.empty());

        assertThrows(TrainerNotFoundException.class, () -> service().getWorkload("Nobody"));
        assertThrows(TrainerNotFoundException.class, () -> service().getMinutes("Nobody", NOV_2026));
    }

    @Test
    void findsByName() {
        List<TrainerWorkload> annas = List.of(annaWith(NOV_2026, 60));
        when(repository.findByTrainerFirstNameAndTrainerLastName("Anna", "Lee")).thenReturn(annas);

        assertEquals(annas, service().findByName("Anna", "Lee"));
    }

    @Test
    void rejectsMissingUpdate() {
        assertThrows(NullPointerException.class, () -> service().apply(null));
    }
}
