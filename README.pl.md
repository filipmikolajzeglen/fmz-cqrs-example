# ExampleEntity w FMZ

[English](README.md) · **Polski**

Jedna encja, dwie publiczne komendy, jedno zapytanie i lokalny odbiorca zdarzeń. Kod wywołań jest w [ExampleEntityUsage.java](src/test/java/com/filipmikolajzeglen/example/ExampleEntityUsage.java). [ExampleEntitySpec](src/test/groovy/com/filipmikolajzeglen/example/ExampleEntitySpec.groovy) uruchamia te przykłady na PostgreSQL i sprawdza SQL.

## Konwencja argumentów

Typy `Input` i `Choice` pochodzą z pakietu `com.filipmikolajzeglen.values`. Assembler wejścia przekazuje intencję wywołującego do operacji wewnętrznej.

| Pole | Pominięcie | Wartość podana |
| --- | --- | --- |
| `Choice<Boolean> active` przy tworzeniu | `Choice.useDefault()` pozwala komendzie ustawić `true` | `Choice.of(false)` tworzy nieaktywną encję |
| `Input<String> description` przy zmianie | `Input.omitted()` zachowuje opis | `Input.of("Opis")` ustawia opis, `Input.of(null)` go usuwa |
| `Input<Boolean> active` w zapytaniu | Brak filtra | `Input.of(false)` wybiera tylko nieaktywne rekordy |

Identyfikator aktualizacji jest wymagany. Jawny `null` w `label`, `minutes` lub `active` jest niedozwolony przy zapisie. Do odczytu z wynikiem 0..1 użyj `ResultStrategy.optional()`. Zwróci `java.util.Optional`.

## Typy domenowe i walidacja

| Pole | DTO w Javie | Model i baza |
| --- | --- | --- |
| `id` | `ExampleEntityId` | JPA generuje `Long`. Zapytanie rozwija ID przy budowaniu filtra. Assembler wyniku opakowuje odczytany identyfikator. |
| `label` | `String` | [ExampleLabel](src/main/java/com/filipmikolajzeglen/example/ExampleLabel.java) odrzuca puste i białe napisy, usuwa skrajne białe znaki. Konwerter zapisuje tekst. |
| `minutes` | `ExampleMinutes` | [ExampleMinutes](src/main/java/com/filipmikolajzeglen/example/ExampleMinutes.java) wymaga dodatniego `int`. [ExampleMinutesConverter](src/main/java/com/filipmikolajzeglen/example/ExampleMinutesConverter.java) zapisuje liczbę całkowitą i odtwarza VO tym samym konstruktorem. |

W kodzie Java przekaż `new ExampleMinutes(15)` i `new ExampleEntityId(1L)`. W JSON nadal są to liczby. Assembler aktualizacji przekształca `Input<String>` w `Input<ExampleLabel>` przez `Assembler.input`. Przekazuje gotowe `Input<ExampleMinutes>` bez zmian.

`@EnableCqrs` z beanem `jakarta.validation.Validator` sprawdza każdą przekazaną operację. Publiczne DTO przechodzi walidację przed assemblerem, a operacja wewnętrzna przed wykonaniem. Dla `Input<@NotNull ExampleMinutes>` pominięcie jest poprawne, a jawny `null` powoduje `ConstraintViolationException`. `ValidationErrors.from(exception)` zwraca błędy z polami `path`, `code` i `message`. Przy konstruowaniu VO tę samą strukturę daje `InvalidValueException.at("minutes")`, np. z kodem `minutes.positive`.

Test używa schematu tworzonego przez Hibernate. Dla istniejącej bazy przenieś `NOT NULL` i `CHECK` do migracji oraz sprawdź wcześniejsze dane. SQL `trim` sprawdza zwykłe spacje, a Java `isBlank` rozpoznaje również inne białe znaki.

## Pełna encja albo wybrane kolumny

```java
var full = ExampleEntityQuery.builder()
      .withActive(Input.of(true))
      .build();

var partial = ExampleEntityQuery.builder()
      .withActive(Input.of(true))
      .withColumns(Input.of(List.of(ExampleEntity::getLabel, ExampleEntity::getMinutes)))
      .build();

var entities = dispatcher.perform(full, ResultStrategy.all());
var rows = dispatcher.perform(partial, ResultStrategy.all());
```

[ExampleEntityQuery](src/main/java/com/filipmikolajzeglen/example/ExampleEntityQuery.java) przechowuje `id`, `active`, `minutes` i `columns`. Konstruktor kopiuje przekazane kolumny. Pole `columns` ma typ `Input<Collection<Getter<ExampleEntity, ?>>>`. Getter wskazuje właściwość encji i pozwala łączyć pola różnych typów w jednym zapytaniu.

```java
var query = DatabaseQuery.builder(ExampleEntity.class)
      .optionally().columns(columns)
      .property(ExampleEntity::getId).optionally().equalTo(id.map(ExampleEntityId::value))
      .property(ExampleEntity::getMinutes).optionally().equalTo(minutes)
      .property(ExampleEntity::getActive).optionally().equalTo(active)
      .orderBy(ExampleEntity::getLabel, Order.Direction.ASC)
      .build();

return context.perform(query, resultStrategy);
```

| Wybór kolumn | Wynik |
|---|---|
| Pominięte `withColumns` lub `withColumns(Input.of(List.of()))` | Pełna encja JPA. |
| `withColumns(Input.of(List.of(ExampleEntity::getLabel, ExampleEntity::getMinutes)))` | SQL pobiera `label` i `minutes`. Pozostałe pola są `null`. |
| Powtórzenie pola | Błąd przed wysłaniem SQL. |

Dla stałego wyboru użyj `.select(ExampleEntity::getLabel, ExampleEntity::getMinutes)` albo `.select(getters)` z niepustą kolekcją. Dla opcjonalnego wyboru `.optionally().columns(columns)` pomija brak wartości i pustą kolekcję. `Input.of(null)` jest błędem dla kolekcji kolumn. Przy porównaniu `equalTo` taki argument oznacza SQL `IS NULL`. Jeżeli ten sam builder ma już ograniczenie, pominięcie zachowuje je. Do jego usunięcia służy `selectAll()`. Częściowa encja jest przeznaczona wyłącznie do odczytu. Pola mogą nadal służyć do filtrowania i sortowania, nawet jeśli ich wartości nie są pobierane.

## Paginacja z kursorem w obu kierunkach

```java
var query = ExampleEntityQueryDTO.builder()
      .withActive(Input.of(true))
      .withColumns(Input.of(List.of(ExampleEntityColumn.LABEL)))
      .build();

var first = dispatcher.perform(query,
      ResultStrategy.<ExampleEntityDTO>cursor(20).orderedByDesc("minutes"));

if (first.hasNext()) {
    var next = dispatcher.perform(query,
          ResultStrategy.<ExampleEntityDTO>cursor(20, first.getNextCursor())
                .orderedByDesc("minutes"));
    if (next.hasPrevious()) {
        var back = dispatcher.perform(query,
              ResultStrategy.<ExampleEntityDTO>cursor(20, next.getPreviousCursor())
                    .orderedByDesc("minutes"));
    }
}
```

Każde wywołanie wykonuje jedno zapytanie. Baza sortuje po minutach malejąco, a następnie po etykiecie i identyfikatorze rosnąco. SQL pobiera `label`, `minutes` i `id`. W DTO tylko `label` ma przypisaną wartość. Assembler dostaje maksymalnie 20 wyników. Dodatkowy wiersz pozwala stwierdzić, czy istnieje kolejna strona. Kursor do przodu pochodzi z ostatniego widocznego wiersza, a do tyłu z pierwszego. W obu kierunkach wywołujesz `cursor(limit, token)`. Przy cofaniu baza odwraca porównania i kolejność, a performer przywraca kolejność prezentacji przed przekazaniem wyników do assemblera.

`hasPrevious()` i `hasNext()` sygnalizują dostępne strony. Na pierwszej `getPreviousCursor()` zwraca `null`. Dla pustej strony oba kursory są puste. Przy kontynuacji podzapytanie `EXISTS` sprawdza drugą stronę z bieżącymi filtrami w tym samym SQL. Test `activeLabels` przechodzi przez trzy strony, wraca do pierwszej i ponownie przechodzi naprzód.

Wybierz `cursor` przy ładowaniu kolejnych rekordów bez liczenia całości. `paged` obsługuje skok do numeru strony i liczbę wszystkich wyników, a `sliced` działa od podanego przesunięcia. Na ostatniej stronie `getNextCursor()` zwraca `null`. W kolejnych żądaniach zachowaj filtry i sortowanie.

Token Base64 zawiera wartości kluczy, również tych pominiętych w DTO. Jest czytelny i niepodpisany. Przy każdym żądaniu ponownie stosuj ograniczenia dostępu. Przy wystawianiu API z wrażliwymi polami sortowania zabezpiecz token w warstwie aplikacji. Zmiana klucza sortowania podczas przeglądania może przesunąć rekord między stronami.

## DTO i assemblery

```java
var created = dispatcher.execute(ExampleEntityCreateCommandDTO.builder()
      .withLabel("A").withMinutes(new ExampleMinutes(15)).build());

var updated = dispatcher.execute(ExampleEntityUpdateCommandDTO.builder()
      .withId(created.getId())
      .withMinutes(Input.of(new ExampleMinutes(30)))
      .withActive(Input.of(false))
      .withDescription(Input.of("Opis"))
      .build());

var query = ExampleEntityQueryDTO.builder()
      .withActive(Input.of(false))
      .withMinutes(Input.of(new ExampleMinutes(30)))
      .withColumns(Input.of(List.of(ExampleEntityColumn.LABEL, ExampleEntityColumn.MINUTES)))
      .build();

var rows = dispatcher.perform(query, ResultStrategy.all());
```

[ExampleEntityQueryAssembler](src/main/java/com/filipmikolajzeglen/example/ExampleEntityQueryAssembler.java) zmienia publiczne nazwy na gettery encji. [ExampleEntityDTOAssembler](src/main/java/com/filipmikolajzeglen/example/ExampleEntityDTOAssembler.java) używa `StandardMapper` i jest wspólny dla odczytu oraz obu komend. Pola `Boolean` i `ExampleMinutes` mogą mieć wartość `null`, dzięki czemu pominięcia nie pomylisz z jawnym `false` ani z liczbą minut. Model DTO ma stały zestaw pól. Przy odczycie sam wynik DTO nie rozróżnia pominiętej kolumny od SQL `NULL`.

| Operacja wewnętrzna | Assembler wejścia | Co się dzieje |
|---|---|---|
| [ExampleEntityCreateCommand](src/main/java/com/filipmikolajzeglen/example/ExampleEntityCreateCommand.java) | [ExampleEntityCreateCommandAssembler](src/main/java/com/filipmikolajzeglen/example/ExampleEntityCreateCommandAssembler.java) | Tworzy encję i zapisuje ją przez `DatabaseCommand.create`. |
| [ExampleEntityUpdateCommand](src/main/java/com/filipmikolajzeglen/example/ExampleEntityUpdateCommand.java) | [ExampleEntityUpdateCommandAssembler](src/main/java/com/filipmikolajzeglen/example/ExampleEntityUpdateCommandAssembler.java) | Pobiera pełną encję po ID i wywołuje `update`. JPA zapisuje zmianę przy zatwierdzeniu transakcji. |
| [ExampleEntityQuery](src/main/java/com/filipmikolajzeglen/example/ExampleEntityQuery.java) | [ExampleEntityQueryAssembler](src/main/java/com/filipmikolajzeglen/example/ExampleEntityQueryAssembler.java) | Przekazuje wybrane kolumny i opcjonalne filtry do `DatabaseQuery`. |

[ExampleEntity](src/main/java/com/filipmikolajzeglen/example/ExampleEntity.java) wymaga gotowych wartości domenowych przy tworzeniu i zachowuje pominięte pola przy zmianie. `@Version` chroni zapis przy równoczesnej modyfikacji. Spring rejestruje assemblery dzięki `@Component` i `@EnableCqrs`. Executor tworzenia i autonomiczna komenda aktualizacji implementują `execute`, a zapytanie `perform`.

## JSON komendy częściowej aktualizacji

Spring Boot rejestruje moduł Jacksona dostarczony przez `@EnableCqrs`. [ExampleConfiguration](src/main/java/com/filipmikolajzeglen/example/ExampleConfiguration.java) rejestruje dwa beany `ScalarCodec` dla ID i minut. Zapis `30` jest poprawny, a `30.0`, `30.5`, `"30"` i liczby spoza zakresu typu są odrzucane przed wysłaniem SQL. Test odczytuje poniższe postacie DTO, przekazuje je do dispatchera i sprawdza wynik w PostgreSQL.

```json
{"id":1,"minutes":{"value":30}}
```

Powyższa komenda zachowa poprzedni opis. Kolejna wyczyści sam opis.

```json
{"id":1,"description":{"value":null}}
```

`"description":{}` oznacza pominięcie pola. Surowe `"description":null` jest niepoprawne, ponieważ DTO wymaga kontenera.

## Gdzie kończy się transakcja?

Dwa testy w [ExampleEntitySpec](src/test/groovy/com/filipmikolajzeglen/example/ExampleEntitySpec.groovy) wywołują ten sam [assembler zgłaszający wyjątek](src/test/java/com/filipmikolajzeglen/example/MappingFailureCommandAssembler.java) po nadaniu ID przez PostgreSQL. Przy publicznej komendzie obsługiwanej przez `CommandAssembler` transakcja nadal trwa. Wyjątek powoduje wycofanie zapisu. Dla samodzielnego `CommandAdapter` bez zewnętrznej transakcji zapis jest już zatwierdzony. Ponowienie całej komendy mogłoby go powielić.

Każde wywołanie pobierające stronę kursorową jest osobnym odczytem, o ile wywołujący nie zapewni szerszej transakcji. Kursor przechowuje pozycję. Nie utrwala migawki bazy.

### Czy komenda zewnętrzna może zapisać wynik zastępczy?

[ExampleEntitySpec](src/test/groovy/com/filipmikolajzeglen/example/ExampleEntitySpec.groovy) sprawdza trzy przypadki na PostgreSQL.

1. `RecoverCommand` przechwytuje wyjątek zgłoszony przez assembler wyniku komendy wewnętrznej po wstawieniu rekordu. Zapis zastępczy także trafia do PostgreSQL. Wspólna transakcja ma status `rollback-only`, więc oba zapisy zostają wycofane. Wywołujący otrzymuje `CommandRollbackException` z błędem assemblera jako przyczyną.
2. Walidacja odrzuca pustą etykietę przed wejściem do interceptora transakcyjnego komendy wewnętrznej. `RecoverCommand` może obsłużyć błąd walidacji i zatwierdzić zapis zastępczy.
3. `StaleUpdateCommand` wczytuje rekord, a drugie połączenie zatwierdza konkurencyjną zmianę. Hibernate wykrywa nieaktualną wartość `@Version` podczas zatwierdzania transakcji. Wywołujący otrzymuje `OptimisticLockingFailureException` ze Springa. W bazie pozostaje zmiana z drugiego połączenia.

## Lokalny kontekst wykonania

[ExampleEntityUsage.createWithCorrelation](src/test/java/com/filipmikolajzeglen/example/ExampleEntityUsage.java) przypisuje przekazany przez wywołującego `UUID requestId` do jednego wywołania dispatchera. Oba assemblery DTO i zagnieżdżone operacje mogą go odczytać bez dodawania pola do komendy lub encji.

```java
var execution = ExecutionContext.empty().with(ExampleEntityContext.CORRELATION_ID, requestId);
var command = ExampleEntityCreateCommandDTO.builder()
      .withLabel("A").withMinutes(new ExampleMinutes(15)).build();
return dispatcher.withContext(execution).execute(command);
```

[ExampleEntityContext](src/main/java/com/filipmikolajzeglen/example/ExampleEntityContext.java) deklaruje `CORRELATION_ID` przez `ContextKey.forAfterCommit`. Gdy klucz jest obecny, [ExampleEntityCreateCommandExecutor](src/main/java/com/filipmikolajzeglen/example/ExampleEntityCreateCommandExecutor.java) odczytuje go w `afterCommit` przez `ExecutionContextProvider.current()` i publikuje lokalne zdarzenie Springa [ExampleEntityCreationReceipt](src/main/java/com/filipmikolajzeglen/example/ExampleEntityCreationReceipt.java). Wycofanie transakcji, również po błędzie assemblera wyniku, anuluje tę operację i zapis do Outboxa.

Lokalne potwierdzenie nie ma ponowień. Trwałe zdarzenie `ExampleEntityCreatedEvent` zachowuje format v1 i własny identyfikator wiadomości. O zapisie metadanych w Outboxie decyduje osobna konfiguracja.

## MDC i polityki aplikacyjne

[ExampleConfiguration](src/main/java/com/filipmikolajzeglen/example/ExampleConfiguration.java) wybiera cztery pola do logowania i definiuje regułę dla komendy zapisującej dziennik. Sposób wywołania dispatchera pozostaje bez zmian.

```java
@Bean
MdcContext mdcContext()
{
   return MdcContext.of(ExampleEntityContext.CORRELATION_ID, InboxContext.CAUSATION_ID)
         .with(InboxContext.MESSAGE_ID, "messageId")
         .with(InboxContext.SUBSCRIBER_ID, "subscriberId");
}

@Bean
ExecutionPolicy creationLogPolicy()
{
   return ExecutionPolicy.forOperation(ExampleEntityLogCreationCommand.class, (context, command) -> {
      if (context.find(InboxContext.MESSAGE_ID).isEmpty()
            || !ExampleEntityEventSubscriber.SUBSCRIBER.equals(context.find(InboxContext.SUBSCRIBER_ID).orElse(null)))
      {
         throw new IllegalStateException("The creation log requires Inbox subscriber "
               + ExampleEntityEventSubscriber.SUBSCRIBER);
      }
   });
}
```

W wynikach testów można prześledzić wywołanie `createWithCorrelation`. Wzorzec Logbacka w [logback-test.xml](src/test/resources/logback-test.xml) odczytuje pola przez `%X{correlationId}`, `%X{messageId}`, `%X{causationId}` oraz `%X{subscriberId}`.

| Etap | Pola MDC zarządzane przez FMZ |
|---|---|
| DTO, komenda tworząca encję i lokalna akcja po zatwierdzeniu | `correlationId` |
| Wysyłka z Outboxa | Wątek wysyłający dostaje `message.metadata()`. Nie dziedziczy MDC nadawcy. |
| Inbox i komenda zapisująca dziennik | `messageId`, `subscriberId` oraz zaimportowane `correlationId` i `causationId`, jeśli występują |
| Powrót, wyjątek lub duplikat | Przywrócenie poprzednich wartości w wątku wywołującym |

`creationLogPolicy` sprawdza identyfikator wiadomości i nazwę odbiorcy przed zapisem. Jeśli odmowa przerwie obsługę w Inboxie, transakcja wycofa potwierdzenie odbioru i zapis do dziennika. [ExampleEntitySpec](src/test/groovy/com/filipmikolajzeglen/example/ExampleEntitySpec.groovy) sprawdza rzeczywiste wpisy w logach, próbę bezpośredniego wywołania z podrobionymi polami MDC, błędnego odbiorcę oraz poprawne ponowienie.

Reguła sprawdza kontekst dostarczenia. Lokalny kod może sam zbudować kontekst. Uwierzytelnianie i sprawdzanie uprawnień użytkownika należy do zaufanego serwisu aplikacji. Pomiń dane logowania i dane osobowe w MDC oraz nagłówkach wiadomości.

## Transactional Outbox

[ExampleEntityCreateCommandExecutor](src/main/java/com/filipmikolajzeglen/example/ExampleEntityCreateCommandExecutor.java) zapisuje encję i zleca publikację typowanego zdarzenia w jednej transakcji. Wywołanie `dispatcher.execute(createDTO)` pozostaje takie samo. Błąd assemblera wycofuje oba zapisy.

```java
var entity = context.execute(DatabaseCommand.create(command.newEntity()));
context.execute(EventPublishCommand.of(new ExampleEntityCreatedEvent(new ExampleEntityId(entity.getId()))));
return entity;
```

[ExampleEntityCreatedEvent](src/main/java/com/filipmikolajzeglen/example/ExampleEntityCreatedEvent.java) zachowuje dotychczasowy temat `example-entity.created.v1` i liczbę w treści JSON. Stały UUID jest częścią koperty. Nadal można obsłużyć oczekujące wiadomości v1. [Nadawca](src/main/java/com/filipmikolajzeglen/example/ExampleEntityOutboxSender.java) używa synchronicznych zdarzeń Springa jako lokalnego transportu.

### Korelacja po restarcie

[ExampleConfiguration](src/main/java/com/filipmikolajzeglen/example/ExampleConfiguration.java) wybiera do trwałego zapisu ten sam klucz, którego używa `createWithCorrelation`.

```java
@Bean
OutboxContext outboxContext()
{
   return OutboxContext.of(ExampleEntityContext.CORRELATION_ID).withCausationId();
}
```

Przykład zapisuje `correlationId` w `fmz_outbox.metadata_json` w tej samej transakcji co encję. [ExampleEntityOutboxSender](src/main/java/com/filipmikolajzeglen/example/ExampleEntityOutboxSender.java) przekazuje całą kopertę lokalnym odbiorcom Springa. Przy każdej próbie `message.metadata().get("correlationId")` zawiera pierwotny UUID jako tekst. Wywołanie bez klucza zapisuje SQL `NULL` i dostarcza pustą mapę. Dwie wiadomości o tej samej korelacji nadal tworzą dwa wpisy dziennika, ponieważ Inbox rozpoznaje duplikaty po odbiorcy i identyfikatorze wiadomości.

Dla bazy z poprzedniej wersji wykonaj wcześniej [outbox-add-metadata.sql](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence/blob/master/src/main/resources/fmz/outbox-add-metadata.sql).

## Transactional Inbox

Odbiorca jawnie wybiera korelację i przyczynę dla dostaw lokalnych oraz Kafki.

```java
@Bean
InboxContext inboxContext()
{
   return InboxContext.of(ExampleEntityContext.CORRELATION_ID, InboxContext.CAUSATION_ID);
}
```

[ExampleEntityLogCreationCommandExecutor](src/main/java/com/filipmikolajzeglen/example/ExampleEntityLogCreationCommandExecutor.java) odczytuje `ExecutionContextProvider.current()` w transakcji odbiorcy. [example-creation-log.sql](src/main/resources/example-creation-log.sql) dodaje trzy opcjonalne kolumny UUID również do istniejącej tabeli przykładu. `message_id` pochodzi z koperty. Brakujące `correlation_id` i `causation_id` pozostają puste. Ponowna dostawa nie tworzy drugiego wpisu. Treść `example-entity.created.v1` nadal jest liczbą.

[ExampleEntityUsage](src/test/java/com/filipmikolajzeglen/example/ExampleEntityUsage.java) pokazuje też konsumenta Kafki. Domyślnie aplikacja używa lokalnego transportu Springa. Klient Kafki jest zależnością testową, więc przykład nie wymaga brokera.

```java
InboxResult receiveFromKafka(ConsumerRecord<String, String> record)
{
   return dispatcher.execute(KafkaInbox.receive(ExampleEntityEventSubscriber.SUBSCRIBER, record));
}
```

Wspólny identyfikator odbiorcy sprawia, że lokalne powtórzenie wiadomości z Kafki jest duplikatem. Offset zatwierdź dopiero po zatwierdzeniu transakcji odbiorcy. Dla wiadomości publikowanych podczas tej dostawy `withCausationId()` wpisuje UUID bieżącej koperty jako bezpośrednią przyczynę. [Test integracyjny Kafki](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence/blob/master/src/test/groovy/com/filipmikolajzeglen/cqrs/persistence/kafka/KafkaDeliverySpec.groovy) pokazuje działanie prawdziwego brokera i trzech powiązanych wiadomości.

[ExampleConfiguration](src/main/java/com/filipmikolajzeglen/example/ExampleConfiguration.java) rejestruje subskrypcję. [ExampleEntityEventSubscriber](src/main/java/com/filipmikolajzeglen/example/ExampleEntityEventSubscriber.java) przekazuje każdą dostawę do dispatchera.

```java
@Bean
EventSubscription<ExampleEntityCreatedEvent> exampleEntityCreatedSubscription() {
   return EventSubscription.of(ExampleEntityEventSubscriber.SUBSCRIBER, ExampleEntityCreatedEvent.class,
         event -> new ExampleEntityLogCreationCommand(event.id()));
}
```

```java
dispatcher.execute(EventReceiveCommand.of(SUBSCRIBER, message));
```

`example-creation-log` identyfikuje logicznego odbiorcę. W nowej transakcji odbiorcy Inbox zapisuje parę `(subscriber_id, message_id)`, a [executor komendy](src/main/java/com/filipmikolajzeglen/example/ExampleEntityLogCreationCommandExecutor.java) dodaje wpis do [example_creation_log](src/main/resources/example-creation-log.sql). Celowo nie ma tu ograniczenia unikalności na tabeli dziennika. Powtórny zapis blokuje Inbox. Wycofanie transakcji usuwa oba wpisy.

[fmz-example.properties](src/main/resources/fmz-example.properties) włącza wysyłkę i inicjalizuje obie tabele FMZ oraz dziennik. Przy wdrożeniu użyj migracji. Dostawę potwierdź dopiero po zatwierdzeniu transakcji odbiorcy. Dla Kafki zastąp lokalny transport przez [KafkaOutboxSender i KafkaInbox](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence/blob/master/README.pl.md#kafka). Kontrakt, subskrypcja i komenda pozostają takie same.

- [OutboxDeliverySpec](src/test/groovy/com/filipmikolajzeglen/example/OutboxDeliverySpec.groovy) symuluje utratę dwóch potwierdzeń i restart aplikacji. Wszystkie trzy dostawy mają ten sam identyfikator korelacji i ten sam identyfikator wiadomości. W bazie są jedna encja, jeden wpis odbioru i jeden wpis dziennika.
- [ExampleEntitySpec](src/test/groovy/com/filipmikolajzeglen/example/ExampleEntitySpec.groovy) sprawdza uszkodzoną wiadomość, udane ponowienie, wycofanie transakcji zewnętrznej, widoczność zmian z innego połączenia i awarię dostarczenia.

## Kontrola transakcji w przykładzie

W [fmz-example.properties](src/main/resources/fmz-example.properties) ustawiliśmy `fmz.cqrs.jpa.require-transactions=true`. Przy starcie FMZ sprawdza, czy `EntityManager` dołącza do transakcji komendy. Kontrola nie zapisuje encji.

W `ExampleEntitySpec` podczas mapowania wyniku `ExampleEntityQueryDTO` próbujemy uruchomić `ExampleEntityUpdateCommandDTO`. Wstrzyknięty dispatcher zgłasza `CommandInQueryException`. Do PostgreSQL trafia tylko zapytanie odczytujące dane, a opis pozostaje bez zmian. Ta zasada synchronicznych wywołań obowiązuje także wtedy, gdy zapytanie wywołała komenda. Komenda może wznowić zapis po powrocie z `perform`.

## Uruchomienie

Przygotuj JDK 21, Maven, Docker oraz `fmz-parent:2.0.4`. Po zainstalowaniu bieżących bibliotek FMZ uruchom w katalogu projektu `mvn clean test`. Testcontainers tworzy osobny kontener PostgreSQL 16.

Jeżeli budujesz biblioteki od początku z sąsiednich katalogów, w PowerShellu użyj poniższych poleceń.

```powershell
foreach ($project in 'fmz-values','fmz-cqrs-core','fmz-cqrs-persistence','fmz-assemblers','fmz-security','fmz-security-vault','fmz-cqrs-spring') {
    mvn -f "../$project/pom.xml" clean install
    if ($LASTEXITCODE -ne 0) { throw "Nie udało się zbudować $project" }
}
mvn clean test
```

## Dostęp partnerów przez REST i gRPC

Pobierz [prezentację HTML po polsku](docs/fmz-cqrs.html) i otwórz plik lokalnie. Profil Spring `client-api` włącza `ExampleClientConfiguration` i `ExampleEntityApi`. Serwery Spring MVC i gRPC Java udostępniają te same trzy operacje i korzystają ze wspólnej polityki dostępu.

```properties
spring.profiles.active=client-api
fmz.security.clients=clients.yml
fmz.security.vault-proxy=https://vault-proxy.internal:8100
```

Skonfiguruj sekrety zgodnie z [FMZ Security Vault](https://github.com/filipmikolajzeglen/fmz-security-vault) i [clients.yml](clients.yml). Ścieżkę do pliku można podać jako bezwzględną.

| Klient | REST | gRPC | Reguła |
|---|---|---|---|
| `partner-a` | `POST /entities` | — | `operations` + `rest` |
| `partner-b` | — | `Find`, `Update` | `groups` + `grpc` |
| `editor` | `GET /entities`, `PATCH /entities/{id}` | `Find`, `Update` | `commands`, `queries` |
| `reader` | `GET /entities` | — | `rest` |

```java
var dto = ExampleEntityQueryDTO.builder()
      .withColumns(Input.of(List.of(ExampleEntityColumn.LABEL, ExampleEntityColumn.MINUTES)))
      .build();
var result = api.findGrpc("partner-b", authorization, dto);
```

`authorization` zawiera pełny nagłówek Bearer. Adapter używa stałej `/example.v1.Entities/Find`. Zmiana na `findRest` dla tego samego klienta spowoduje odmowę. Samo prawo do wyszukiwania nie ogranicza własności rekordów. Zastosuj odpowiednie warunki domenowe przed stronicowaniem.

`ExampleClientSpec` uruchamia PostgreSQL, wczytuje ten sam YAML z testowym źródłem sekretów i sprawdza skutki w bazie oraz w Outboxie. `PublicApiSpec` kompiluje publiczne DTO bez klas implementacji. `mvn test` w tym projekcie nie wymaga działającego Vaulta.

### Uruchomienie obu serwerów

`ExampleApplication` włącza profil `client-api`. Spring MVC na `127.0.0.1:8080` i gRPC Java na `127.0.0.1:9090` współdzielą dispatcher, bazę i politykę. Poniższe polecenia PowerShell 7 uruchom w katalogu projektu. Wymagają Javy 21, Mavena, Dockera, lokalnych bibliotek FMZ i osobnej sesji terminala na czas próby. Maven generuje klienta i serwer z [entities.proto](src/main/proto/entities.proto).

Tylko do lokalnej próby użyj dodatkowego profilu `local-secrets`. Poniższy skrypt generuje odrębne tokeny w pamięci, uruchamia tymczasową bazę i pozostawia konsolę dostępną do wykonania żądań. Nie używaj prawdziwych tokenów. Serwery korzystają z lokalnych połączeń bez TLS. W środowisku zewnętrznym zabezpiecz transport TLS, użyj Vaulta i skonfiguruj migracje schematu.

```powershell
mvn clean verify
if ($LASTEXITCODE -ne 0) { throw 'Build failed' }

function New-FmzDemoToken {
    $bytes = [System.Security.Cryptography.RandomNumberGenerator]::GetBytes(32)
    [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+','-').Replace('/','_')
}
$env:FMZ_DEMO_PARTNER_A = New-FmzDemoToken
$env:FMZ_DEMO_PARTNER_B = New-FmzDemoToken
$env:FMZ_DEMO_EDITOR = New-FmzDemoToken
$env:FMZ_DEMO_READER = New-FmzDemoToken
$env:POSTGRES_PASSWORD = New-FmzDemoToken
$db = docker run --rm -d -e POSTGRES_PASSWORD -p 127.0.0.1::5432 postgres:16-alpine
if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL failed' }
$port = (docker port $db 5432/tcp).Split(':')[-1]
$env:SPRING_DATASOURCE_URL = "jdbc:postgresql://127.0.0.1:$port/postgres"
$env:SPRING_DATASOURCE_USERNAME = 'postgres'
$env:SPRING_DATASOURCE_PASSWORD = $env:POSTGRES_PASSWORD
$env:SPRING_JPA_HIBERNATE_DDL_AUTO = 'create'
$env:SPRING_PROFILES_ACTIVE = 'local-secrets'
$jar = (Get-ChildItem target/*-server.jar).FullName
$app = Start-Process java -ArgumentList ('-jar "' + $jar + '"') -PassThru -NoNewWindow
```

Poczekaj na komunikat `Started ExampleApplication`. Używaj tej samej sesji. `create` służy wyłącznie powyższej jednorazowej bazie. Aby użyć Vaulta w nowej sesji, pomiń `local-secrets`, ustaw `FMZ_SECURITY_VAULT_PROXY`, `FMZ_SECURITY_CLIENTS` oraz dane połączenia z bazą. Serwis sprawdza aktualny plik po starcie i odświeża go co 30 sekund po zakończeniu poprzedniego odczytu. Zmiana zmiennej środowiskowej trybu lokalnego wymaga ponownego uruchomienia procesu.

### Żądania HTTP i gRPC

```powershell
$base = 'http://127.0.0.1:8080/entities'
$writer = @{'X-Client-Id'='partner-a'; Authorization="Bearer $env:FMZ_DEMO_PARTNER_A"}
$reader = @{'X-Client-Id'='reader'; Authorization="Bearer $env:FMZ_DEMO_READER"}
$editor = @{'X-Client-Id'='editor'; Authorization="Bearer $env:FMZ_DEMO_EDITOR"}
$row = Invoke-RestMethod $base -Method Post -Headers $writer -ContentType 'application/json' -Body '{"label":"Demo","minutes":15}'
Invoke-RestMethod "${base}?active=true&columns=LABEL,MINUTES" -Headers $reader
Invoke-RestMethod "$base/$($row.id)" -Method Patch -Headers $editor -ContentType 'application/json' -Body '{"description":{"value":"Hello"}}'
(Invoke-WebRequest $base -Headers $writer -SkipHttpErrorCheck).StatusCode  # 403
```

W `PATCH /entities/{id}` pole `id` w treści jest opcjonalne i musi być zgodne ze ścieżką. Aby wyczyścić opis, wyślij `{"description":{"value":null}}`. `GET /entities` przyjmuje również `id` oraz `minutes`. W żądaniach gRPC pola `optional` rozróżniają brak wartości i `false`, a `clearDescription: {}` usuwa opis.

Do wywołania gRPC z terminala użyj [grpcurl](https://github.com/fullstorydev/grpcurl). Opcja `-expand-headers` pobiera token z otoczenia procesu. Polecenia korzystają z lokalnego kontraktu Protobuf.

```powershell
$rpc = @('-plaintext','-import-path','src/main/proto','-proto','entities.proto','-expand-headers',
         '-H','x-client-id: partner-b','-H','authorization: Bearer ${FMZ_DEMO_PARTNER_B}')
grpcurl @rpc -d '{"active":true,"columns":["LABEL","MINUTES"]}' 127.0.0.1:9090 example.v1.Entities/Find
grpcurl @rpc -d '{"label":"Denied","minutes":15}' 127.0.0.1:9090 example.v1.Entities/Create
```

Pierwsze wywołanie zwraca projekcję, drugie kończy się `PERMISSION_DENIED`. W konfiguracji przykładowej żaden klient nie ma prawa do `Create` przez gRPC. Test zmienia kopię pliku, sprawdza udany zapis i wycofuje stary token.

| Sytuacja | HTTP | gRPC |
|---|---|---|
| Brak, powtórzenie lub błędna para nagłówków | 401 | `UNAUTHENTICATED` |
| Brak uprawnienia | 403 | `PERMISSION_DENIED` |
| Sekret niedostępny | 503 | `UNAVAILABLE` |
| Błędne dane | 400 | `INVALID_ARGUMENT` |
| Brak obiektu do edycji | 404 | `NOT_FOUND` |

Zakończ próbę i zamknij sesję terminala, aby usunąć zmienne z tymczasowymi danymi.

```powershell
Stop-Process -Id $app.Id
docker stop $db
```

Sam test sieciowy uruchomisz przez `mvn test -Dtest=NetworkAuthorizationTest`. Używa losowych portów, PostgreSQL w Testcontainers i lokalnego dostawcy sekretów. Obejmuje wszystkie 24 kombinacje klienta, metody i kanału oraz testy rotacji, błędów, projekcji, aktualizacji i braku nieuprawnionych wpisów w Outboxie.
