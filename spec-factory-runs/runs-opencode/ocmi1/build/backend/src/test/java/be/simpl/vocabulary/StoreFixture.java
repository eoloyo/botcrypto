package be.simpl.vocabulary;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.function.Consumer;
import org.apache.jena.query.QueryExecution;
import org.apache.jena.query.QueryExecutionBuilder;
import org.apache.jena.query.QuerySolution;
import org.apache.jena.query.ResultSet;
import org.apache.jena.rdfconnection.RDFConnection;
import org.apache.jena.rdfconnection.RDFConnectionFuseki;
import org.apache.jena.rdfconnection.RDFConnectionRemoteBuilder;
import org.apache.jena.update.UpdateExecution;
import org.apache.jena.update.UpdateExecutionBuilder;
import org.mockito.MockedStatic;

final class StoreFixture implements AutoCloseable {
  final VocabularyStore store;
  final CircuitBreakerRegistry registry = CircuitBreakerRegistry.ofDefaults();
  final RDFConnection connection = mock(RDFConnection.class);
  final List<String> queries = new ArrayList<>();
  final List<String> updates = new ArrayList<>();
  private final Queue<Object> queryOutcomes = new ArrayDeque<>();
  private final Queue<Throwable> updateFailures = new ArrayDeque<>();
  private final MockedStatic<RDFConnectionFuseki> staticConnection;

  StoreFixture() {
    RDFConnectionRemoteBuilder builder = mock(RDFConnectionRemoteBuilder.class);
    when(builder.destination(anyString())).thenReturn(builder);
    when(builder.httpClient(any())).thenReturn(builder);
    when(builder.build()).thenReturn(connection);
    staticConnection = mockStatic(RDFConnectionFuseki.class);
    staticConnection.when(RDFConnectionFuseki::create).thenReturn(builder);
    QueryExecutionBuilder queryBuilder = mock(QueryExecutionBuilder.class);
    when(connection.newQuery()).thenReturn(queryBuilder);
    when(queryBuilder.query(anyString()))
        .thenAnswer(
            invocation -> {
              queries.add(invocation.getArgument(0));
              return queryBuilder;
            });
    when(queryBuilder.timeout(anyLong(), any())).thenReturn(queryBuilder);
    when(queryBuilder.build())
        .thenAnswer(
            invocation -> {
              QueryExecution execution = mock(QueryExecution.class);
              when(execution.execSelect())
                  .thenAnswer(
                      result -> {
                        Object outcome = queryOutcomes.poll();
                        if (outcome instanceof Throwable throwable) {
                          throw throwable;
                        }
                        if (outcome instanceof List<?> rows) {
                          return resultSet(rows);
                        }
                        return resultSet(List.of());
                      });
              return execution;
            });
    UpdateExecutionBuilder updateBuilder = mock(UpdateExecutionBuilder.class);
    when(connection.newUpdate()).thenReturn(updateBuilder);
    when(updateBuilder.update(anyString()))
        .thenAnswer(
            invocation -> {
              updates.add(invocation.getArgument(0));
              return updateBuilder;
            });
    when(updateBuilder.timeout(anyLong(), any())).thenReturn(updateBuilder);
    when(updateBuilder.build())
        .thenAnswer(
            invocation -> {
              UpdateExecution execution = mock(UpdateExecution.class);
              doAnswer(
                      result -> {
                        Throwable failure = updateFailures.poll();
                        if (failure != null) {
                          throw failure;
                        }
                        return null;
                      })
                  .when(execution)
                  .execute();
              return execution;
            });
    store =
        new VocabularyStore(
            "http://store:3030",
            "read-user",
            "read-password",
            "update-user",
            "update-password",
            new ObjectMapper(),
            registry);
  }

  void rows(List<QuerySolution> rows) {
    queryOutcomes.add(rows);
  }

  void queryFailure(Throwable failure) {
    queryOutcomes.add(failure);
  }

  void updateFailure(Throwable failure) {
    updateFailures.add(failure);
  }

  String lastQuery() {
    return queries.getLast();
  }

  String lastUpdate() {
    return updates.getLast();
  }

  @Override
  public void close() {
    staticConnection.close();
  }

  @SuppressWarnings("unchecked")
  private static ResultSet resultSet(List<?> rows) {
    ResultSet resultSet = mock(ResultSet.class);
    doAnswer(
            invocation -> {
              Consumer<QuerySolution> consumer = invocation.getArgument(0);
              ((List<QuerySolution>) rows).forEach(consumer);
              return null;
            })
        .when(resultSet)
        .forEachRemaining(any());
    return resultSet;
  }
}
