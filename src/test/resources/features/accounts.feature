Feature: Trainee and trainer accounts
  Trainees and trainers register themselves and get a generated username and password.
  They log in with them to get a token for the rest of the API.

  Scenario: A new trainee registers and logs in
    When "John Smith" registers as a trainee
    Then the response status is 201
    And the response contains a username starting with "John.Smith" and a password
    When "John Smith" logs in with their password
    Then the response status is 200
    And the response contains a token

  Scenario: A login with the wrong password is refused
    Given a trainee "John Smith"
    When "John Smith" logs in with the password "not-the-password"
    Then the response status is 401

  Scenario Outline: A registration without a name is rejected
    When a trainee registers with first name "<first name>" and last name "<last name>"
    Then the response status is 400
    And the error lists the field "<missing field>"

    Examples:
      | first name | last name | missing field |
      |            | Smith     | firstName     |
      | John       |           | lastName      |

  Scenario: The API can't be used without a token
    When someone without a token asks for the training types
    Then the response status is 401
