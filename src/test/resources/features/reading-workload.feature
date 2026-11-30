Feature: A trainer reads their workload
  Gym CRM asks the Trainer Workload service over REST, with its own service token. Here that service is a
  stand-in that answers as each scenario says.

  Background:
    Given a trainer "Anna Lee" specialised in "Yoga"

  Scenario: The trainer sees their minutes per month
    Given the workload service has 60 minutes in 2026-11 for "Anna Lee"
    When "Anna Lee" reads their workload
    Then the response status is 200
    And the workload shows 60 minutes in 2026-11
    And the workload service was asked for "Anna Lee" with a service token and the request's transaction id

  Scenario: A trainer without trainings has an empty workload
    Given the workload service knows nothing about "Anna Lee"
    When "Anna Lee" reads their workload
    Then the response status is 200
    And the workload has no months

  Scenario: The workload service is down
    Given the workload service fails with status 500
    When "Anna Lee" reads their workload
    Then the response status is 503

  Scenario: The workload service rejects Gym CRM's token
    Given the workload service fails with status 401
    When "Anna Lee" reads their workload
    Then the response status is 502

  Scenario: A trainee can't read a trainer's workload
    Given a trainee "John Smith"
    And the workload service has 60 minutes in 2026-11 for "Anna Lee"
    When "John Smith" reads the workload of "Anna Lee"
    Then the response status is 403
