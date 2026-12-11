Feature: The service behind the reverse proxy
  The operator runs the service behind a reverse proxy on the home server, which the members reach
  over HTTPS. The proxy passes each request on and names the network address the request came from;
  it adds that address after whatever the request already named, on the same line of the request's
  header or on a header line of its own, so only the last address it names is the one the proxy saw.
  The proxy also says whether the request reached it over HTTPS or over plain HTTP; of what it says
  there, too, only the last entry counts, and only "https", in any capitals, means HTTPS. The
  operator names the proxy's network address in the service's configuration. The service believes
  what a request claims about where it came from, its network address and whether it came over
  HTTPS, only when the request itself comes from the proxy's address, and of the addresses only the
  last one; any other request is counted and logged at the address it came from, and without a named
  proxy the service believes no request at all, the proxy's own included. Where the last entry the
  proxy names is not one network address, or it names none, the request is counted and logged at the
  proxy's address. Behind the proxy the throttle counts and the log names the member's network
  address, as "Request throttling and the request log" and "Request throttling with a login" say for
  a client that reaches the service directly. What a login over HTTPS is kept for is in "A login
  over HTTPS". Not covered here: how the proxy is set up, and that every other program on the home
  server that sends requests from the proxy's address would be believed like the proxy.

  Background:
    Given the guild bank ledger holds:
      | Zeitpunkt        | Avatar | Betrag | Vorgang    |
      | 01.01.2026 12:00 | Aurora | 1000   | Einzahlung |
      | 02.01.2026 12:00 | Boreas | 750    | Einzahlung |
    And the daily collection has run
    And Aurora has chosen the password "Sommer-2026!"
    And Boreas has chosen the password "Winter-2026!"

  Rule: Through the reverse proxy, a request counts and is logged at the last network address the proxy names

    Scenario Outline: A request <login> the reverse proxy at "<proxy>" passes on naming <named> counts and is logged at "<counted>"
      Where the proxy names more than one address, the client wrote all but the last itself and the
      proxy added the one it saw after them. With a login, Boreas's request comes 30 seconds after
      Aurora's was turned away, within her minute.

      Given the operator has named "<proxy>" as the network address of the reverse proxy
      And a client at the network address "<first>" <earlier> was turned away through the reverse proxy for sending too many requests
      When the reverse proxy passes on a request <request> with the browser "Firefox/128.0", naming <named>
      Then the operator finds <result>
      And the operator finds the request's line in the service's log naming "<counted>" and "Firefox/128.0", not "<not counted>"

      Examples: without a login
        | login           | proxy        | first       | earlier         | request                            | named                                                                           | result                                               | counted     | not counted    |
        | without a login | 192.0.2.10   | 203.0.113.7 | without a login | for the login page without a login | the network address "203.0.113.7"                                               | the client turned away for sending too many requests | 203.0.113.7 | 192.0.2.10     |
        | without a login | 192.0.2.10   | 203.0.113.7 | without a login | for the login page without a login | the network address "203.0.113.8"                                               | the request served                                   | 203.0.113.8 | 192.0.2.10     |
        | without a login | 192.0.2.10   | 203.0.113.7 | without a login | for the login page without a login | the network address "2001:db8::8"                                               | the request served                                   | 2001:db8::8 | 192.0.2.10     |
        | without a login | 192.0.2.10   | 203.0.113.7 | without a login | for the login page without a login | the network addresses "203.0.113.8, 203.0.113.7"                                | the client turned away for sending too many requests | 203.0.113.7 | 203.0.113.8    |
        | without a login | 192.0.2.10   | 203.0.113.7 | without a login | for the login page without a login | the network addresses "203.0.113.7, 203.0.113.8"                                | the request served                                   | 203.0.113.8 | 203.0.113.7    |
        | without a login | 192.0.2.10   | 203.0.113.7 | without a login | for the login page without a login | the entries "not-an-address, 203.0.113.7"                                       | the client turned away for sending too many requests | 203.0.113.7 | not-an-address |
        | without a login | 192.0.2.10   | 203.0.113.7 | without a login | for the login page without a login | the network address "203.0.113.8" on a first line and "203.0.113.7" on a second | the client turned away for sending too many requests | 203.0.113.7 | 203.0.113.8    |
        | without a login | 2001:db8::10 | 203.0.113.7 | without a login | for the login page without a login | the network address "203.0.113.8"                                               | the request served                                   | 203.0.113.8 | 2001:db8::10   |

      Examples: with a login
        | login        | proxy      | first       | earlier               | request                                                               | named                             | result                                               | counted     | not counted |
        | with a login | 192.0.2.10 | 203.0.113.7 | logged in as "Aurora" | with the login of "Boreas" 30 seconds after the first was turned away | the network address "203.0.113.7" | the client turned away for sending too many requests | 203.0.113.7 | 192.0.2.10  |
        | with a login | 192.0.2.10 | 203.0.113.7 | logged in as "Aurora" | with the login of "Boreas" 30 seconds after the first was turned away | the network address "203.0.113.8" | the request served                                   | 203.0.113.8 | 192.0.2.10  |

      @wip
      Examples: an IPv6 address the proxy names counts with its network, and the log names the whole address
        An IPv6 network is the first four of the eight groups an address is written in, "::" standing
        for groups of 0, as "Request throttling and the request log" says; "2001:db8:0:2::8" lies in
        the network of "2001:db8:0:2::7", "2001:db8:0:3::8" in the next one.

        | login           | proxy      | first           | earlier         | request                            | named                                 | result                                               | counted         | not counted |
        | without a login | 192.0.2.10 | 2001:db8:0:2::7 | without a login | for the login page without a login | the network address "2001:db8:0:2::8" | the client turned away for sending too many requests | 2001:db8:0:2::8 | 192.0.2.10  |
        | without a login | 192.0.2.10 | 2001:db8:0:2::7 | without a login | for the login page without a login | the network address "2001:db8:0:3::8" | the request served                                   | 2001:db8:0:3::8 | 192.0.2.10  |

  Rule: The service believes what a request claims about where it came from only when the request comes from the reverse proxy
    A claimed network address would show in the throttle and the log, a claimed HTTPS in what the
    browser is asked to keep; each row names the claim, and its outcome says where the operator
    finds it.

    Scenario Outline: <claim> that <who> claims is not believed, <setting>
      Given <before>
      When <sender> <does>, claiming <claimed>
      Then the operator finds <result>

      Examples: a claimed network address, found in the throttle and the log
        | claim             | who                                                | setting                                   | before                                                                                                                                                                               | sender                                                | does                                                                                             | claimed                    | result                                                                                                                                                        |
        | A network address | a client on the internet                           | with a reverse proxy named                | the operator has named "192.0.2.10" as the network address of the reverse proxy, and the network address "203.0.113.7" was turned away for sending too many requests without a login | a client at the network address "203.0.113.7"         | asks for the login page without a login directly at the service with the browser "Firefox/128.0" | to come from "203.0.113.8" | the client turned away for sending too many requests, and the request's line in the service's log naming "203.0.113.7" and "Firefox/128.0", not "203.0.113.8" |
        | A network address | a machine beside the reverse proxy, in its network | with a reverse proxy named                | the operator has named "192.0.2.10" as the network address of the reverse proxy, and the network address "192.0.2.100" was turned away for sending too many requests without a login | a client at the network address "192.0.2.100"         | asks for the login page without a login directly at the service with the browser "Firefox/128.0" | to come from "203.0.113.8" | the client turned away for sending too many requests, and the request's line in the service's log naming "192.0.2.100" and "Firefox/128.0", not "203.0.113.8" |
        | A network address | the reverse proxy itself                           | without a reverse proxy named             | the operator has named no reverse proxy, and the network address "192.0.2.10" was turned away for sending too many requests without a login                                          | the reverse proxy at the network address "192.0.2.10" | passes on a request for the login page without a login with the browser "Firefox/128.0"          | to come from "203.0.113.8" | the client turned away for sending too many requests, and the request's line in the service's log naming "192.0.2.10" and "Firefox/128.0", not "203.0.113.8"  |
        | A network address | the reverse proxy itself                           | with the reverse proxy address left blank | the operator has left the reverse proxy address blank, and the network address "192.0.2.10" was turned away for sending too many requests without a login                            | the reverse proxy at the network address "192.0.2.10" | passes on a request for the login page without a login with the browser "Firefox/128.0"          | to come from "203.0.113.8" | the client turned away for sending too many requests, and the request's line in the service's log naming "192.0.2.10" and "Firefox/128.0", not "203.0.113.8"  |

      Examples: a claimed HTTPS, found in what the browser is asked to keep
        | claim | who                                                | setting                                   | before                                                                          | sender                                                | does                                                                         | claimed                 | result                              |
        | HTTPS | a client on the internet                           | with a reverse proxy named                | the operator has named "192.0.2.10" as the network address of the reverse proxy | a client at the network address "203.0.113.7"         | logs in as "Aurora" with the password "Sommer-2026!" directly at the service | to have come over HTTPS | the login not marked for HTTPS only |
        | HTTPS | a machine beside the reverse proxy, in its network | with a reverse proxy named                | the operator has named "192.0.2.10" as the network address of the reverse proxy | a client at the network address "192.0.2.100"         | logs in as "Aurora" with the password "Sommer-2026!" directly at the service | to have come over HTTPS | the login not marked for HTTPS only |
        | HTTPS | the reverse proxy itself                           | without a reverse proxy named             | the operator has named no reverse proxy                                         | the reverse proxy at the network address "192.0.2.10" | passes on a login as "Aurora" with the password "Sommer-2026!"               | to have come over HTTPS | the login not marked for HTTPS only |
        | HTTPS | the reverse proxy itself                           | with the reverse proxy address left blank | the operator has left the reverse proxy address blank                           | the reverse proxy at the network address "192.0.2.10" | passes on a login as "Aurora" with the password "Sommer-2026!"               | to have come over HTTPS | the login not marked for HTTPS only |

  Rule: Where the last entry the reverse proxy names is no network address, or it names none, the request counts at the proxy's address

    Background:
      The proxy's own address has already used up its requests, so a request counted there is turned
      away.

      Given the operator has named "192.0.2.10" as the network address of the reverse proxy
      And the network address "192.0.2.10" was turned away for sending too many requests without a login

    Scenario Outline: A request the reverse proxy passes on naming <kind> counts at the proxy's address
      When the reverse proxy passes on a request for the login page without a login with the browser "Firefox/128.0", naming <named>
      Then the operator finds the client turned away for sending too many requests
      And the operator finds the request's line in the service's log naming <logged>

      Examples:
        | kind                                                        | named                                     | logged                                                    |
        | no network address                                          | no network address                        | "192.0.2.10" and "Firefox/128.0"                          |
        | a word, not an address                                      | the entry "not-an-address"                | "192.0.2.10" and "Firefox/128.0", not "not-an-address"    |
        | an address with a port                                      | the entry "203.0.113.8:443"               | "192.0.2.10" and "Firefox/128.0", not "203.0.113.8"       |
        | an IPv6 address in brackets with a port                     | the entry "[2001:db8::8]:443"             | "192.0.2.10" and "Firefox/128.0", not "2001:db8::8"       |
        | a host name every machine knows                             | the entry "localhost"                     | "192.0.2.10" and "Firefox/128.0", not "localhost"         |
        | a short form of an address                                  | the entry "203.0.113"                     | "192.0.2.10" and "Firefox/128.0", not "203.0.113"         |
        | an address out of range                                     | the entry "256.0.113.7"                   | "192.0.2.10" and "Firefox/128.0", not "256.0.113.7"       |
        | an address followed by words meant to look like a log entry | the entry "203.0.113.8 INFO forged entry" | "192.0.2.10" and "Firefox/128.0", not "INFO forged entry" |
        | a list whose last entry is no address                       | the entries "203.0.113.8, not-an-address" | "192.0.2.10" and "Firefox/128.0", not "203.0.113.8"       |
        | a list whose last entry is empty                            | the entries "203.0.113.8,"                | "192.0.2.10" and "Firefox/128.0", not "203.0.113.8"       |

  Rule: Of what the reverse proxy says about HTTPS, the last entry counts, and only "https" in any capitals means HTTPS

    Background:
      Given the operator has named "192.0.2.10" as the network address of the reverse proxy

    Scenario Outline: A login the reverse proxy passes on, saying <said> about HTTPS, is <mark>
      When the reverse proxy passes on a login as "Aurora" with the password "Sommer-2026!", saying <said> about HTTPS
      Then the operator finds the login <mark>

      Examples:
        | said          | mark                      |
        | "HTTPS"       | marked for HTTPS only     |
        | nothing       | not marked for HTTPS only |
        | "yes"         | not marked for HTTPS only |
        | "https, http" | not marked for HTTPS only |
        | "http, https" | marked for HTTPS only     |
