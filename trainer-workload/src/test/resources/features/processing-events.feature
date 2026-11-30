Feature: Training events update the trainer's summary
  Gym CRM sends every added or deleted training to the queue "trainer-workload.updates". For each event the
  service finds the trainer's summary in MongoDB by username, creates it if there is none, adds or subtracts
  the training's minutes in its month, and saves it.

  Scenario: The first training of a trainer creates their summary
    When an ADD event for trainer "Anna.Lee" arrives with 60 minutes on 2026-11-20
    Then the summary of "Anna.Lee" shows 60 minutes in 2026-11
    And the summary of "Anna.Lee" has the name "Anna" "Lee" and status active

  Scenario: Trainings are added up per month and year, and deleted ones subtracted
    When these events for trainer "Anna.Lee" arrive:
      | action | date       | minutes |
      | ADD    | 2026-11-03 | 60      |
      | ADD    | 2026-11-20 | 45      |
      | ADD    | 2027-01-10 | 30      |
      | DELETE | 2026-11-03 | 60      |
    Then the summary of "Anna.Lee" is:
      | year | month | minutes |
      | 2026 | 11    | 45      |
      | 2027 | 1     | 30      |

  Scenario: Deleting the only training leaves the trainer without months
    Given trainer "Anna.Lee" has these trainings:
      | date       | minutes |
      | 2026-11-03 | 60      |
    When a DELETE event for trainer "Anna.Lee" arrives with 60 minutes on 2026-11-03
    Then the summary of "Anna.Lee" has no months

  Scenario: A month never drops below zero
    Given trainer "Anna.Lee" has these trainings:
      | date       | minutes |
      | 2026-11-03 | 30      |
    When a DELETE event for trainer "Anna.Lee" arrives with 60 minutes on 2026-11-20
    Then the summary of "Anna.Lee" has no months

  Scenario: The latest event updates the trainer's name and status
    Given trainer "Anna.Lee" has these trainings:
      | date       | minutes |
      | 2026-11-03 | 60      |
    When an ADD event for trainer "Anna.Lee" arrives with the name "Annie" "Leigh" and status inactive
    Then the summary of "Anna.Lee" has the name "Annie" "Leigh" and status inactive

  Scenario: A DELETE for a trainer without a summary changes nothing
    When a DELETE event for trainer "Ghost.Trainer" arrives with 60 minutes on 2026-11-20
    Then there is no summary for "Ghost.Trainer"

  Scenario Outline: An event without required information goes to the dead letter queue
    When an event for trainer "Anna.Lee" arrives without "<field>"
    Then the message is moved to the dead letter queue with the reason "Invalid message: <field> must not be <problem>"
    And there is no summary for "Anna.Lee"

    Examples:
      | field            | problem |
      | trainerUsername  | blank   |
      | trainerFirstName | blank   |
      | trainerLastName  | blank   |
      | isActive         | null    |
      | trainingDate     | null    |
      | trainingDuration | null    |
      | actionType       | null    |

  Scenario Outline: An event with an invalid value goes to the dead letter queue
    When an event for trainer "Anna.Lee" arrives with "<field>" set to "<value>"
    Then the message is moved to the dead letter queue with the reason "Invalid message: <reason>"
    And there is no summary for "Anna.Lee"

    Examples:
      | field            | value     | reason                                  |
      | trainingDuration | -30       | trainingDuration must be greater than 0 |
      | trainingDate     | yesterday | Unreadable JSON                         |
      | actionType       | UPDATE    | Unreadable JSON                         |

  Scenario: A message that isn't JSON goes to the dead letter queue
    When a message that isn't JSON arrives
    Then the message is moved to the dead letter queue with the reason "Invalid message: Unreadable JSON"
