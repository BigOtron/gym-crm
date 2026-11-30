Feature: Gym CRM reads a trainer's summary over REST
  Only Gym CRM may read, with a short-lived token signed with the secret both services share and carrying
  the scope "workload.read".

  Background:
    Given trainer "Anna.Lee" has these trainings:
      | date       | minutes |
      | 2026-11-03 | 60      |
      | 2026-11-20 | 45      |
      | 2027-01-10 | 30      |

  Scenario: Gym CRM reads a trainer's minutes per year and month
    When Gym CRM reads the workload of "Anna.Lee"
    Then the response status is 200
    And the response shows trainer "Anna.Lee" as "ACTIVE" with these minutes:
      | year | month | minutes |
      | 2026 | 11    | 105     |
      | 2027 | 1     | 30      |

  Scenario: Gym CRM reads one month
    When Gym CRM reads the minutes of "Anna.Lee" in 2026-11
    Then the response status is 200
    And the response shows 105 minutes

  Scenario: A month without trainings has 0 minutes
    When Gym CRM reads the minutes of "Anna.Lee" in 2026-12
    Then the response status is 200
    And the response shows 0 minutes

  Scenario: An unknown trainer is not found
    When Gym CRM reads the workload of "Nobody.Here"
    Then the response status is 404

  Scenario Outline: An invalid month is rejected
    When Gym CRM reads the minutes of "Anna.Lee" in month <month> of 2026
    Then the response status is 400

    Examples:
      | month |
      | 0     |
      | 13    |

  Scenario: A caller without a token is refused
    When a caller without a token reads the workload of "Anna.Lee"
    Then the response status is 401
    And the response explains "Missing, invalid or expired token"

  Scenario: A forged token is refused
    When a caller with a token signed with another secret reads the workload of "Anna.Lee"
    Then the response status is 401

  Scenario: A token without the read scope is refused
    When a caller with a token for the scope "workload.write" reads the workload of "Anna.Lee"
    Then the response status is 403
    And the response explains "The token does not allow this operation"
