# ExampleEntity w FMZ

[English](README.md) · **Polski**

Jedna encja, dwie komendy i jedno zapytanie. Kod wywołań jest w [ExampleEntityUsage.java](src/test/java/com/filipmikolajzeglen/example/ExampleEntityUsage.java). [ExampleEntitySpec](src/test/groovy/com/filipmikolajzeglen/example/ExampleEntitySpec.groovy) uruchamia te przykłady na PostgreSQL i sprawdza SQL.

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

## Transactional Outbox

[ExampleEntityCreateCommandExecutor](src/main/java/com/filipmikolajzeglen/example/ExampleEntityCreateCommandExecutor.java) zapisuje encję i jej powiadomienie w jednej transakcji. Wywołanie `dispatcher.execute(createDTO)` pozostaje bez zmian. Gdy komenda otwiera transakcję, pomyślny powrót oznacza zatwierdzenie obu rekordów. Wysyłka odbywa się osobno.

```java
var entity = context.execute(DatabaseCommand.create(command.newEntity()));
context.execute(EnqueueMessageCommand.of(ExampleEntityCreatedEvent.TOPIC, entity.getId().toString()));
return entity;
```

Temat wiadomości to `example-entity.created.v1`, a treścią jest dziesiętny zapis identyfikatora encji. [Nadawca](src/main/java/com/filipmikolajzeglen/example/ExampleEntityOutboxSender.java) publikuje [zdarzenie](src/main/java/com/filipmikolajzeglen/example/ExampleEntityCreatedEvent.java) ze stałym UUID wiadomości i identyfikatorem encji. Przykład korzysta z synchronicznych odbiorców Springa. W produkcji przekaż UUID jako klucz idempotencji i poczekaj na potwierdzenie systemu zewnętrznego. W razie błędu zgłoś wyjątek, aby proces wysyłający ponowił próbę.

[fmz-example.properties](src/main/resources/fmz-example.properties) ładuje `classpath:fmz/outbox.sql` i włącza automatyczną wysyłkę. We wdrażanej usłudze przygotuj schemat przez migracje. Domyślnie proces sprawdza tabelę co sekundę, ponawia wysyłkę bez limitu z odstępem rosnącym do pięciu minut i zachowuje wysłane rekordy. Po awarii wiadomość może trafić do odbiorcy ponownie. Rozpoznawaj duplikaty po `messageId`. Zobacz [ustawienia i wznawianie wysyłki](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence/blob/master/README.pl.md#transactional-outbox).

- [OutboxDeliverySpec](src/test/groovy/com/filipmikolajzeglen/example/OutboxDeliverySpec.groovy) po pierwszej nieudanej próbie uruchamia Springa ponownie na tej samej bazie PostgreSQL. Trzecia próba udaje się automatycznie. ID pozostaje takie samo, a encja powstaje raz.
- [ExampleEntitySpec](src/test/groovy/com/filipmikolajzeglen/example/ExampleEntitySpec.groovy) wyłącza harmonogram i uruchamia wysyłkę ręcznie, aby sprawdzić wycofanie transakcji, widoczność danych z drugiego połączenia i błąd wysyłki. Po błędzie assemblera wyniku w tabeli outbox nie pozostaje rekord. Błąd akcji `afterCommit` nie cofnie już zatwierdzonej wiadomości.

## Kontrola transakcji w przykładzie

W [fmz-example.properties](src/main/resources/fmz-example.properties) ustawiliśmy `fmz.cqrs.jpa.require-transactions=true`. Przy starcie FMZ sprawdza, czy `EntityManager` dołącza do transakcji komendy. Kontrola nie zapisuje encji.

W `ExampleEntitySpec` podczas mapowania wyniku `ExampleEntityQueryDTO` próbujemy uruchomić `ExampleEntityUpdateCommandDTO`. Wstrzyknięty dispatcher zgłasza `CommandInQueryException`. Do PostgreSQL trafia tylko zapytanie odczytujące dane, a opis pozostaje bez zmian. Ta zasada synchronicznych wywołań obowiązuje także wtedy, gdy zapytanie wywołała komenda. Komenda może wznowić zapis po powrocie z `perform`.

## Uruchomienie

Przygotuj JDK 21, Maven, Docker oraz `fmz-parent:2.0.4`. Po zainstalowaniu bieżących bibliotek FMZ uruchom w katalogu projektu `mvn clean test`. Testcontainers tworzy osobny kontener PostgreSQL 16.

Jeżeli budujesz biblioteki od początku z sąsiednich katalogów, w PowerShellu użyj poniższych poleceń.

```powershell
foreach ($project in 'fmz-values','fmz-cqrs-core','fmz-cqrs-persistence','fmz-cqrs-spring','fmz-assemblers') {
    mvn -f "../$project/pom.xml" clean install
    if ($LASTEXITCODE -ne 0) { throw "Nie udało się zbudować $project" }
}
mvn clean test
```
