# Katalog wideo z FMZ CQRS

[English](README.md) · **Polski**

Autor dodaje film „Domowa pizza” o długości 12 minut. Widz otwiera listę aktywnych nagrań. [Prezentacja HTML](docs/fmz-cqrs.html) pokazuje te same operacje, ich kod oraz animacje dostarczania zdarzeń. Pobierz plik, otwórz go w przeglądarce i użyj strzałek. Klawisz `T` otwiera spis treści.

[Video](src/main/java/com/filipmikolajzeglen/example/Video.java) przechowuje metadane filmu. Plik wideo pozostaje poza katalogiem. Pole `duration` podajemy w pełnych minutach. [VideoUsage](src/test/java/com/filipmikolajzeglen/example/VideoUsage.java) pokazuje tworzenie, edycję i odczyt. [VideoSpec](src/test/groovy/com/filipmikolajzeglen/example/VideoSpec.groovy) sprawdza te operacje na PostgreSQL.

**Zmiana kontraktu przykładu.** Uruchom katalog na świeżej bazie demonstracyjnej. Nowe nazwy to `/videos`, `video.v1.Videos`, `title`, `duration` i `video.created.v1`. Zaktualizuj klientów, plik uprawnień i wygenerowane klasy z [videos.proto](src/main/proto/videos.proto). Projekt nie migruje danych ani zaległych zdarzeń poprzedniego przykładu. Filtr `active=true` wybiera widok listy. Sam dostęp do metody wyszukiwania nie ogranicza klienta do aktywnych filmów.

## Gdzie umieścić kod operacji

- Operacja autonomiczna zawiera logikę biznesową i korzysta z kontekstu FMZ. [VideoUpdateCommand](src/main/java/com/filipmikolajzeglen/example/VideoUpdateCommand.java) może wywołać komendę lub zapytanie. [VideoQuery](src/main/java/com/filipmikolajzeglen/example/VideoQuery.java) może wywoływać wyłącznie zapytania. W tej konwencji obie klasy zlecają dostęp do zasobów innym operacjom.
- Gdy potrzebujemy wstrzykniętej usługi lub bezpośredniego dostępu do zasobu, dane operacji trzymamy w `Command` lub `Query`, a logikę w wykonawcy. W katalogu umieszczamy `Executor` z metodą `execute` wewnątrz komendy. Analogicznie dla własnego zapytania można zagnieździć `Performer` z metodą `perform`. Dispatcher rozpoznaje typ operacji z interfejsu wykonawcy.
- [VideoCreateCommand.Executor](src/main/java/com/filipmikolajzeglen/example/VideoCreateCommand.java) korzysta z kontekstu i usług Springa. [VideoLogCreationCommand.Executor](src/main/java/com/filipmikolajzeglen/example/VideoLogCreationCommand.java) używa `JdbcTemplate` w transakcji odbiorcy. Spring rejestruje oba zagnieżdżone rekordy przez `@Component`.

W [prezentacji](docs/fmz-cqrs.html) rozdział 13 pokazuje pełne deklaracje klas i rekordów z numerami wierszy. Klawisz `End` prowadzi do animacji od `POST /videos` po zapis w historii. W przykładzie transportem lokalnym jest Spring. Zatwierdzenie filmu i Outboxa umożliwia zwrot HTTP 201 niezależnie od zakończenia dostawy. Test `NetworkAuthorizationTest.authorizedCreateReachesTheHistorySubscriberAfterCommit` sprawdza ten przepływ z testowym źródłem sekretów.

## Dziewięć strategii wyniku

Slajd 31 pokazuje wszystkie strategie dla jednego zapytania z dwoma dopasowaniami. Każdy wiersz odpowiada osobnemu wywołaniu dispatchera. Animacja kolejno podświetla wyniki. Wybierz nazwę strategii, aby zatrzymać się przy jej odpowiedzi.

| Wywołanie | Zastosowanie |
| --- | --- |
| `single()` | Dokładnie jedno dopasowanie. Brak lub kilka to błąd. |
| `optional()` | Zero albo jedno dopasowanie jako `Optional`. Kilka to błąd. |
| `first()` | Pierwszy wynik według kolejności lub pusty `Optional`. |
| `all()` | Lista wszystkich dopasowań. |
| `exist()` | Czy istnieje przynajmniej jedno dopasowanie. |
| `count()` | Liczba dopasowań jako `long`. |
| `paged(page, size)` | Numer strony od zera, zawartość, liczba wyników i stron. |
| `sliced(offset, limit)` | Fragment po pominięciu `offset` wierszy oraz informacja, czy jest następny. |
| `cursor(limit)` i `cursor(limit, token)` | Okno z kursorami poprzedniej i następnej strony. |

Wariant `paged(page, size, totalCount)` wykorzystuje podaną sumę przy przetwarzaniu listy w pamięci. W `DatabaseQuery` wykonawca JPA sam zlicza wyniki. [VideoSpec](src/test/groovy/com/filipmikolajzeglen/example/VideoSpec.groovy) sprawdza oba przypadki i wszystkie strategie. Dla filtrów zakresowych użyj `lessThan`, `lessThanOrEqualTo`, `greaterThan` lub `greaterThanOrEqualTo`. `optionally()` pomija warunek dla `Input.omitted()`, a dla `Input.of(null)` odrzuca granicę.

## Spring Data JPA i FMZ na tych samych danych

Z JDK 21, Mavenem, lokalnie zainstalowanymi bibliotekami FMZ i uruchomionym Dockerem wykonaj `mvn test -Dtest=VideoCatalogComparisonTest`. [Test porównawczy](src/test/java/com/filipmikolajzeglen/springdata/VideoCatalogComparisonTest.java) uruchamia oba warianty na tym samym PostgreSQL w osobnych tabelach. Tworzy filmy „Domowa pizza”, „Apetyt” i „Próba”, a następnie ukrywa „Próbę”.

| Operacja | Spring Data JPA | FMZ |
| --- | --- | --- |
| Zapis filmu i wiadomości | [VideoService](src/test/java/com/filipmikolajzeglen/springdata/VideoService.java) ma dwie operacje `save` w jednej transakcji | [VideoCreateCommand.Executor](src/main/java/com/filipmikolajzeglen/example/VideoCreateCommand.java) zapisuje film i zgłasza `VideoCreatedEvent` |
| Lista aktywnych | [VideoRepository](src/test/java/com/filipmikolajzeglen/springdata/VideoRepository.java) zwraca rekordy `VideoSummary` | [VideoQuery](src/main/java/com/filipmikolajzeglen/example/VideoQuery.java) przyjmuje filtr i wybór kolumn, a `all()` zwraca listę |
| Licznik | `countByActiveTrue()` | Ten sam obiekt zapytania ze strategią `count()` |

W obu wariantach test sprawdza wybór tylko kolumn `title` i `duration`, kolejność „Apetyt” (5 min), „Domowa pizza” (12 min), wynik licznika 2 i wycofanie zapisu filmu po błędzie zapisu zdarzenia. To porównanie zachowania. Nie mierzy czasu wykonania.

Wariant Spring Data JPA używa zwykłego serwisu i repozytoriów bez importów FMZ. Działa w źródłach testowych, poza skanowaniem aplikacji. Zakres porównania zapisu kończy się na trwałym dodaniu wiadomości do kolejki. W FMZ dalszą wysyłkę i obsługę duplikatów sprawdza [OutboxDeliverySpec](src/test/groovy/com/filipmikolajzeglen/example/OutboxDeliverySpec.groovy).

### Dynamiczne wyszukiwanie w obu wariantach

W spisie treści prezentacji wybierz **07 Specification i FMZ**. Test dodaje do trzech filmów „Chleb” (25 min) i „Lemoniadę” (8 min). Szukamy aktywnych nagrań do 12 minut włącznie, od najdłuższego. Strona 0 zawiera „Domową pizzę” i „Lemoniadę”, a strona 1 tylko „Apetyt”. Łącznie są 3 wyniki i 2 strony.

**Spring Data JPA**

```java
var page = service.search(true, 12, List.of(TITLE, DURATION),
      DURATION, Sort.Direction.DESC, 0, 2);
```

**FMZ**

```java
var query = VideoQueryDTO.builder()
      .withActive(Input.of(true))
      .withMaxDuration(Input.of(new VideoDuration(12)))
      .withColumns(Input.of(List.of(TITLE, DURATION)))
      .build();
var request = new VideoPageRequest(0, 2, DURATION, Order.Direction.DESC);
var page = dispatcher.perform(query, request.strategy());
```

W obu fragmentach `TITLE` i `DURATION` pochodzą z [VideoColumn](src/main/java/com/filipmikolajzeglen/example/VideoColumn.java). Zmień kolumny na `List.of(TITLE)`, aby pobrać same tytuły i zachować sortowanie po czasie. Przy remisie decydują tytuł i identyfikator filmu. Test sprawdza SQL, kolejność i liczniki także dla pustego wyniku, brakujących filtrów i strony poza zakresem.

- **Spring Data JPA.** [VideoSpecifications](src/test/java/com/filipmikolajzeglen/springdata/VideoSpecifications.java) łączy podane warunki przez `and`. Dla pełnych encji wystarczy `videos.findAll(spec, request)`. W tym projekcie na Spring Data JPA 3.4.3 test z `findBy`, `as(TitleOnly.class)` i `project("title")` zwraca widok z tytułem, ale SQL wybiera sześć kolumn. [VideoSelectionImpl](src/test/java/com/filipmikolajzeglen/springdata/VideoSelectionImpl.java) używa tej samej specyfikacji i Criteria API, aby dynamicznie ograniczyć `SELECT`. [VideoService](src/test/java/com/filipmikolajzeglen/springdata/VideoService.java) składa stronę przez `PageableExecutionUtils`, które wywołuje licznik, gdy jest potrzebny.
- **FMZ.** [VideoQueryAssembler](src/main/java/com/filipmikolajzeglen/example/VideoQueryAssembler.java) tłumaczy listę pól na metody klasy `Video`. [VideoQuery](src/main/java/com/filipmikolajzeglen/example/VideoQuery.java) określa filtry i kolumny, a [VideoPageRequest](src/main/java/com/filipmikolajzeglen/example/VideoPageRequest.java) łączy `paged` z `orderedBy`. Nazwy do sortowania pochodzą z `sortableAs` w [VideoDTOAssembler](src/main/java/com/filipmikolajzeglen/example/VideoDTOAssembler.java). Obsługę projekcji i stronicowania można wykorzystać w kolejnych zapytaniach.

## Konwencja argumentów

Typy `Input` i `Choice` pochodzą z pakietu `com.filipmikolajzeglen.values`. Assembler wejścia przekazuje intencję wywołującego do operacji wewnętrznej.

| Pole | Pominięcie | Wartość podana |
| --- | --- | --- |
| `Choice<Boolean> active` przy tworzeniu | `Choice.useDefault()` pozwala komendzie ustawić `true` | `Choice.of(false)` tworzy nieaktywną encję |
| `Input<String> description` przy zmianie | `Input.omitted()` zachowuje opis | `Input.of("Opis")` ustawia opis, `Input.of(null)` go usuwa |
| `Input<Boolean> active` w zapytaniu | Brak filtra | `Input.of(false)` wybiera tylko nieaktywne rekordy |

Identyfikator aktualizacji jest wymagany. Jawny `null` w `title`, `duration` lub `active` jest niedozwolony przy zapisie. Do odczytu z wynikiem 0..1 użyj `ResultStrategy.optional()`. Zwróci `java.util.Optional`.

## Typy domenowe i walidacja

| Pole | DTO w Javie | Model i baza |
| --- | --- | --- |
| `id` | `VideoId` | JPA generuje `Long`. Konstruktor `VideoId` wymaga wartości dodatniej. Zapytanie rozwija ID przy budowaniu filtra. Assembler wyniku opakowuje odczytany identyfikator. |
| `title` | `String` | [VideoTitle](src/main/java/com/filipmikolajzeglen/example/VideoTitle.java) odrzuca puste i białe napisy, usuwa skrajne białe znaki. Konwerter zapisuje tekst. |
| `duration` | `VideoDuration` | [VideoDuration](src/main/java/com/filipmikolajzeglen/example/VideoDuration.java) wymaga dodatniego `int`. [VideoDurationConverter](src/main/java/com/filipmikolajzeglen/example/VideoDurationConverter.java) zapisuje liczbę całkowitą i odtwarza VO tym samym konstruktorem. |

W kodzie Java przekaż `new VideoDuration(15)` i `new VideoId(1L)`. W JSON nadal są to liczby. Assembler aktualizacji przekształca `Input<String>` w `Input<VideoTitle>` przez `Assembler.input`. Przekazuje gotowe `Input<VideoDuration>` bez zmian.

`@EnableCqrs` z beanem `jakarta.validation.Validator` sprawdza każdą przekazaną operację. Publiczne DTO przechodzi walidację przed assemblerem, a operacja wewnętrzna przed wykonaniem. Dla `Input<@NotNull VideoDuration>` pominięcie jest poprawne, a jawny `null` powoduje `ConstraintViolationException`. `ValidationErrors.from(exception)` zwraca błędy z polami `path`, `code` i `message`. Przy konstruowaniu VO tę samą strukturę daje `InvalidValueException.at("duration")`, np. z kodem `duration.positive`.

Test używa schematu tworzonego przez Hibernate. Dla istniejącej bazy przenieś `NOT NULL` i `CHECK` do migracji oraz sprawdź wcześniejsze dane. SQL `trim` sprawdza zwykłe spacje, a Java `isBlank` rozpoznaje również inne białe znaki.

## Pełna encja albo wybrane kolumny

```java
var full = VideoQuery.builder()
      .withActive(Input.of(true))
      .build();

var partial = VideoQuery.builder()
      .withActive(Input.of(true))
      .withColumns(Input.of(List.of(Video::getTitle, Video::getDuration)))
      .build();

var videos = dispatcher.perform(full, ResultStrategy.all());
var rows = dispatcher.perform(partial, ResultStrategy.all());
```

[VideoQuery](src/main/java/com/filipmikolajzeglen/example/VideoQuery.java) przechowuje `id`, `active`, `duration`, `maxDuration` i `columns`. Konstruktor kopiuje przekazane kolumny. Pole `columns` ma typ `Input<Collection<Getter<Video, ?>>>`. Getter wskazuje właściwość encji i pozwala łączyć pola różnych typów w jednym zapytaniu.

```java
var query = DatabaseQuery.builder(Video.class)
      .optionally().columns(columns)
      .property(Video::getId).optionally().equalTo(id.map(VideoId::value))
      .property(Video::getDuration).optionally().equalTo(duration)
      .property(Video::getActive).optionally().equalTo(active)
      .property(Video::getDuration).optionally().lessThanOrEqualTo(maxDuration)
      .orderBy(Video::getTitle, Order.Direction.ASC)
      .build();

return context.perform(query, resultStrategy);
```

| Wybór kolumn | Wynik |
|---|---|
| Pominięte `withColumns` lub `withColumns(Input.of(List.of()))` | Pełna encja JPA. |
| `withColumns(Input.of(List.of(Video::getTitle, Video::getDuration)))` | SQL pobiera `title` i `duration`. Pozostałe pola są `null`. |
| Powtórzenie pola | Błąd przed wysłaniem SQL. |

Dla stałego wyboru użyj `.select(Video::getTitle, Video::getDuration)` albo `.select(getters)` z niepustą kolekcją. Dla opcjonalnego wyboru `.optionally().columns(columns)` pomija brak wartości i pustą kolekcję. `Input.of(null)` jest błędem dla kolekcji kolumn. Przy porównaniu `equalTo` taki argument oznacza SQL `IS NULL`. Jeżeli ten sam builder ma już ograniczenie, pominięcie zachowuje je. Do jego usunięcia służy `selectAll()`. Częściowa encja jest przeznaczona wyłącznie do odczytu. Pola mogą nadal służyć do filtrowania i sortowania, nawet jeśli ich wartości nie są pobierane.

## Paginacja z kursorem w obu kierunkach

```java
var query = VideoQueryDTO.builder()
      .withActive(Input.of(true))
      .withColumns(Input.of(List.of(VideoColumn.TITLE)))
      .build();

var first = dispatcher.perform(query,
      ResultStrategy.<VideoDTO>cursor(20).orderedByDesc("duration"));

if (first.hasNext()) {
    var next = dispatcher.perform(query,
          ResultStrategy.<VideoDTO>cursor(20, first.getNextCursor())
                .orderedByDesc("duration"));
    if (next.hasPrevious()) {
        var back = dispatcher.perform(query,
              ResultStrategy.<VideoDTO>cursor(20, next.getPreviousCursor())
                    .orderedByDesc("duration"));
    }
}
```

Każde wywołanie wykonuje jedno zapytanie. Baza sortuje po minutach malejąco, a następnie po tytule i identyfikatorze rosnąco. SQL pobiera `title`, `duration` i `id`. W DTO tylko `title` ma przypisaną wartość. Assembler dostaje maksymalnie 20 wyników. Dodatkowy wiersz pozwala stwierdzić, czy istnieje kolejna strona. Kursor do przodu pochodzi z ostatniego widocznego wiersza, a do tyłu z pierwszego. W obu kierunkach wywołujesz `cursor(limit, token)`. Przy cofaniu baza odwraca porównania i kolejność, a performer przywraca kolejność prezentacji przed przekazaniem wyników do assemblera.

`hasPrevious()` i `hasNext()` sygnalizują dostępne strony. Na pierwszej `getPreviousCursor()` zwraca `null`. Dla pustej strony oba kursory są puste. Przy kontynuacji podzapytanie `EXISTS` sprawdza drugą stronę z bieżącymi filtrami w tym samym SQL. Test `activeTitles` przechodzi przez trzy strony, wraca do pierwszej i ponownie przechodzi naprzód.

Wybierz `cursor` przy ładowaniu kolejnych rekordów bez liczenia całości. `paged` obsługuje skok do numeru strony i liczbę wszystkich wyników, a `sliced` działa od podanego przesunięcia. Na ostatniej stronie `getNextCursor()` zwraca `null`. W kolejnych żądaniach zachowaj filtry i sortowanie.

Token Base64 zawiera wartości kluczy, również tych pominiętych w DTO. Jest czytelny i niepodpisany. Przy każdym żądaniu ponownie stosuj ograniczenia dostępu. Przy wystawianiu API z wrażliwymi polami sortowania zabezpiecz token w warstwie aplikacji. Zmiana klucza sortowania podczas przeglądania może przesunąć rekord między stronami.

## DTO i assemblery

```java
var created = dispatcher.execute(VideoCreateCommandDTO.builder()
      .withTitle("Domowa pizza").withDuration(new VideoDuration(12)).build());

var updated = dispatcher.execute(VideoUpdateCommandDTO.builder()
      .withId(created.getId())
      .withDuration(Input.of(new VideoDuration(30)))
      .withActive(Input.of(false))
      .withDescription(Input.of("Opis"))
      .build());

var query = VideoQueryDTO.builder()
      .withActive(Input.of(false))
      .withDuration(Input.of(new VideoDuration(30)))
      .withColumns(Input.of(List.of(VideoColumn.TITLE, VideoColumn.DURATION)))
      .build();

var rows = dispatcher.perform(query, ResultStrategy.all());
```

[VideoQueryAssembler](src/main/java/com/filipmikolajzeglen/example/VideoQueryAssembler.java) zmienia publiczne nazwy na gettery encji. [VideoDTOAssembler](src/main/java/com/filipmikolajzeglen/example/VideoDTOAssembler.java) używa `StandardMapper` i jest wspólny dla odczytu oraz obu komend. Pola `Boolean` i `VideoDuration` mogą mieć wartość `null`, dzięki czemu pominięcia nie pomylisz z jawnym `false` ani z liczbą minut. Model DTO ma stały zestaw pól. Przy odczycie sam wynik DTO nie rozróżnia pominiętej kolumny od SQL `NULL`.

| Operacja wewnętrzna | Assembler wejścia | Co się dzieje |
|---|---|---|
| [VideoCreateCommand](src/main/java/com/filipmikolajzeglen/example/VideoCreateCommand.java) | [VideoCreateCommandAssembler](src/main/java/com/filipmikolajzeglen/example/VideoCreateCommandAssembler.java) | Tworzy encję i zapisuje ją przez `DatabaseCommand.create`. |
| [VideoUpdateCommand](src/main/java/com/filipmikolajzeglen/example/VideoUpdateCommand.java) | [VideoUpdateCommandAssembler](src/main/java/com/filipmikolajzeglen/example/VideoUpdateCommandAssembler.java) | Pobiera pełną encję po ID i wywołuje `update`. JPA zapisuje zmianę przy zatwierdzeniu transakcji. |
| [VideoQuery](src/main/java/com/filipmikolajzeglen/example/VideoQuery.java) | [VideoQueryAssembler](src/main/java/com/filipmikolajzeglen/example/VideoQueryAssembler.java) | Przekazuje wybrane kolumny i opcjonalne filtry do `DatabaseQuery`. |

[Video](src/main/java/com/filipmikolajzeglen/example/Video.java) wymaga gotowych wartości domenowych przy tworzeniu i zachowuje pominięte pola przy zmianie. `@Version` chroni zapis przy równoczesnej modyfikacji. Spring rejestruje assemblery dzięki `@Component` i `@EnableCqrs`. Executor tworzenia i autonomiczna komenda aktualizacji implementują `execute`, a zapytanie `perform`.

## JSON komendy częściowej aktualizacji

Spring Boot rejestruje moduł Jacksona dostarczony przez `@EnableCqrs`. [VideoConfiguration](src/main/java/com/filipmikolajzeglen/example/VideoConfiguration.java) rejestruje dwa beany `ScalarCodec` dla ID i minut. Zapis `30` jest poprawny, a `30.0`, `30.5`, `"30"` i liczby spoza zakresu typu są odrzucane przed wysłaniem SQL. Test odczytuje poniższe postacie DTO, przekazuje je do dispatchera i sprawdza wynik w PostgreSQL.

```json
{"id":1,"duration":{"value":30}}
```

Powyższa komenda zachowa poprzedni opis. Kolejna wyczyści sam opis.

```json
{"id":1,"description":{"value":null}}
```

`"description":{}` oznacza pominięcie pola. Surowe `"description":null` jest niepoprawne, ponieważ DTO wymaga kontenera.

## Gdzie kończy się transakcja?

Dwa testy w [VideoSpec](src/test/groovy/com/filipmikolajzeglen/example/VideoSpec.groovy) wywołują ten sam [assembler zgłaszający wyjątek](src/test/java/com/filipmikolajzeglen/example/MappingFailureCommandAssembler.java) po nadaniu ID przez PostgreSQL. Przy publicznej komendzie obsługiwanej przez `CommandAssembler` transakcja nadal trwa. Wyjątek powoduje wycofanie zapisu. Dla samodzielnego `CommandAdapter` bez zewnętrznej transakcji zapis jest już zatwierdzony. Ponowienie całej komendy mogłoby go powielić.

Każde wywołanie pobierające stronę kursorową jest osobnym odczytem, o ile wywołujący nie zapewni szerszej transakcji. Kursor przechowuje pozycję. Nie utrwala migawki bazy.

### Czy komenda zewnętrzna może zapisać wynik zastępczy?

[VideoSpec](src/test/groovy/com/filipmikolajzeglen/example/VideoSpec.groovy) sprawdza trzy przypadki na PostgreSQL.

1. `RecoverCommand` przechwytuje wyjątek zgłoszony przez assembler wyniku komendy wewnętrznej po wstawieniu rekordu. Zapis zastępczy także trafia do PostgreSQL. Wspólna transakcja ma status `rollback-only`, więc oba zapisy zostają wycofane. Wywołujący otrzymuje `CommandRollbackException` z błędem assemblera jako przyczyną.
2. Walidacja odrzuca pusty tytuł przed wejściem do interceptora transakcyjnego komendy wewnętrznej. `RecoverCommand` może obsłużyć błąd walidacji i zatwierdzić zapis zastępczy.
3. `StaleUpdateCommand` wczytuje rekord, a drugie połączenie zatwierdza konkurencyjną zmianę. Hibernate wykrywa nieaktualną wartość `@Version` podczas zatwierdzania transakcji. Wywołujący otrzymuje `OptimisticLockingFailureException` ze Springa. W bazie pozostaje zmiana z drugiego połączenia.

## Lokalny kontekst wykonania

[VideoUsage.createWithCorrelation](src/test/java/com/filipmikolajzeglen/example/VideoUsage.java) przypisuje przekazany przez wywołującego `UUID requestId` do jednego wywołania dispatchera. Oba assemblery DTO i zagnieżdżone operacje mogą go odczytać bez dodawania pola do komendy lub encji.

```java
var execution = ExecutionContext.empty().with(VideoContext.CORRELATION_ID, requestId);
var command = VideoCreateCommandDTO.builder()
      .withTitle("Domowa pizza").withDuration(new VideoDuration(12)).build();
return dispatcher.withContext(execution).execute(command);
```

[VideoContext](src/main/java/com/filipmikolajzeglen/example/VideoContext.java) deklaruje `CORRELATION_ID` przez `ContextKey.forAfterCommit`. Gdy klucz jest obecny, [VideoCreateCommand.Executor](src/main/java/com/filipmikolajzeglen/example/VideoCreateCommand.java) odczytuje go w `afterCommit` przez `ExecutionContextProvider.current()` i publikuje lokalne zdarzenie Springa [VideoCreationReceipt](src/main/java/com/filipmikolajzeglen/example/VideoCreationReceipt.java). Wycofanie transakcji, również po błędzie assemblera wyniku, anuluje tę operację i zapis do Outboxa.

Lokalne potwierdzenie nie ma ponowień. Trwałe zdarzenie `VideoCreatedEvent` zachowuje format v1 i własny identyfikator wiadomości. O zapisie metadanych w Outboxie decyduje osobna konfiguracja.

## MDC i polityki aplikacyjne

[VideoConfiguration](src/main/java/com/filipmikolajzeglen/example/VideoConfiguration.java) wybiera cztery pola do logowania i definiuje regułę dla komendy zapisującej dziennik. Sposób wywołania dispatchera pozostaje bez zmian.

```java
@Bean
MdcContext mdcContext()
{
   return MdcContext.of(VideoContext.CORRELATION_ID, InboxContext.CAUSATION_ID)
         .with(InboxContext.MESSAGE_ID, "messageId")
         .with(InboxContext.SUBSCRIBER_ID, "subscriberId");
}

@Bean
ExecutionPolicy creationLogPolicy()
{
   return ExecutionPolicy.forOperation(VideoLogCreationCommand.class, (context, command) -> {
      if (context.find(InboxContext.MESSAGE_ID).isEmpty()
            || !VideoEventSubscriber.SUBSCRIBER.equals(context.find(InboxContext.SUBSCRIBER_ID).orElse(null)))
      {
         throw new IllegalStateException("The creation log requires Inbox subscriber "
               + VideoEventSubscriber.SUBSCRIBER);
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

`creationLogPolicy` sprawdza identyfikator wiadomości i nazwę odbiorcy przed zapisem. Jeśli odmowa przerwie obsługę w Inboxie, transakcja wycofa potwierdzenie odbioru i zapis do dziennika. [VideoSpec](src/test/groovy/com/filipmikolajzeglen/example/VideoSpec.groovy) sprawdza rzeczywiste wpisy w logach, próbę bezpośredniego wywołania z podrobionymi polami MDC, błędnego odbiorcę oraz poprawne ponowienie.

Reguła sprawdza kontekst dostarczenia. Lokalny kod może sam zbudować kontekst. Uwierzytelnianie i sprawdzanie uprawnień użytkownika należy do zaufanego serwisu aplikacji. Pomiń dane logowania i dane osobowe w MDC oraz nagłówkach wiadomości.

## Transactional Outbox

[VideoCreateCommand.Executor](src/main/java/com/filipmikolajzeglen/example/VideoCreateCommand.java) zapisuje encję i zleca publikację typowanego zdarzenia w jednej transakcji. Wywołanie `dispatcher.execute(createDTO)` pozostaje takie samo. Błąd assemblera wycofuje oba zapisy.

```java
var video = context.execute(DatabaseCommand.create(command.newVideo()));
context.execute(EventPublishCommand.of(new VideoCreatedEvent(new VideoId(video.getId()))));
return video;
```

[VideoCreatedEvent](src/main/java/com/filipmikolajzeglen/example/VideoCreatedEvent.java) definiuje temat `video.created.v1` i liczbę w treści JSON. Stały UUID jest częścią koperty. [Nadawca](src/main/java/com/filipmikolajzeglen/example/VideoOutboxSender.java) używa synchronicznych zdarzeń Springa jako lokalnego transportu.

### Korelacja po restarcie

[VideoConfiguration](src/main/java/com/filipmikolajzeglen/example/VideoConfiguration.java) wybiera do trwałego zapisu ten sam klucz, którego używa `createWithCorrelation`.

```java
@Bean
OutboxContext outboxContext()
{
   return OutboxContext.of(VideoContext.CORRELATION_ID).withCausationId();
}
```

Przykład zapisuje `correlationId` w `fmz_outbox.metadata_json` w tej samej transakcji co encję. [VideoOutboxSender](src/main/java/com/filipmikolajzeglen/example/VideoOutboxSender.java) przekazuje całą kopertę lokalnym odbiorcom Springa. Przy każdej próbie `message.metadata().get("correlationId")` zawiera pierwotny UUID jako tekst. Wywołanie bez klucza zapisuje SQL `NULL` i dostarcza pustą mapę. Dwie wiadomości o tej samej korelacji nadal tworzą dwa wpisy dziennika, ponieważ Inbox rozpoznaje duplikaty po odbiorcy i identyfikatorze wiadomości.

Jeśli tabela FMZ Outbox nie ma jeszcze kolumny metadanych, zastosuj [outbox-add-metadata.sql](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence/blob/master/src/main/resources/fmz/outbox-add-metadata.sql).

## Transactional Inbox

Odbiorca jawnie wybiera korelację i przyczynę dla dostaw lokalnych oraz Kafki.

```java
@Bean
InboxContext inboxContext()
{
   return InboxContext.of(VideoContext.CORRELATION_ID, InboxContext.CAUSATION_ID);
}
```

[VideoLogCreationCommand.Executor](src/main/java/com/filipmikolajzeglen/example/VideoLogCreationCommand.java) odczytuje `ExecutionContextProvider.current()` w transakcji odbiorcy. [video-creation-log.sql](src/main/resources/video-creation-log.sql) tworzy tabelę historii z obowiązkowym identyfikatorem wiadomości i dwoma opcjonalnymi identyfikatorami. `message_id` pochodzi z koperty. Brakujące `correlation_id` i `causation_id` pozostają puste. Ponowna dostawa nie tworzy drugiego wpisu. Treść `video.created.v1` nadal jest liczbą.

[VideoUsage](src/test/java/com/filipmikolajzeglen/example/VideoUsage.java) pokazuje też konsumenta Kafki. Domyślnie aplikacja używa lokalnego transportu Springa. Klient Kafki jest zależnością testową, więc przykład nie wymaga brokera.

```java
InboxResult receiveFromKafka(ConsumerRecord<String, String> record)
{
   return dispatcher.execute(KafkaInbox.receive(VideoEventSubscriber.SUBSCRIBER, record));
}
```

Wspólny identyfikator odbiorcy sprawia, że lokalne powtórzenie wiadomości z Kafki jest duplikatem. Offset zatwierdź dopiero po zatwierdzeniu transakcji odbiorcy. Dla wiadomości publikowanych podczas tej dostawy `withCausationId()` wpisuje UUID bieżącej koperty jako bezpośrednią przyczynę. [Test integracyjny Kafki](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence/blob/master/src/test/groovy/com/filipmikolajzeglen/cqrs/persistence/kafka/KafkaDeliverySpec.groovy) pokazuje działanie prawdziwego brokera i trzech powiązanych wiadomości.

[VideoConfiguration](src/main/java/com/filipmikolajzeglen/example/VideoConfiguration.java) rejestruje subskrypcję. [VideoEventSubscriber](src/main/java/com/filipmikolajzeglen/example/VideoEventSubscriber.java) przekazuje każdą dostawę do dispatchera.

```java
@Bean
EventSubscription<VideoCreatedEvent> videoCreatedSubscription() {
   return EventSubscription.of(VideoEventSubscriber.SUBSCRIBER, VideoCreatedEvent.class,
         event -> new VideoLogCreationCommand(event.id()));
}
```

```java
dispatcher.execute(EventReceiveCommand.of(SUBSCRIBER, message));
```

`video-creation-log` identyfikuje logicznego odbiorcę. W nowej transakcji odbiorcy Inbox zapisuje parę `(subscriber_id, message_id)`, a [executor komendy](src/main/java/com/filipmikolajzeglen/example/VideoLogCreationCommand.java) dodaje wpis do [video_creation_log](src/main/resources/video-creation-log.sql). Celowo nie ma tu ograniczenia unikalności na tabeli dziennika. Powtórny zapis blokuje Inbox. Wycofanie transakcji usuwa oba wpisy.

[fmz-example.properties](src/main/resources/fmz-example.properties) włącza wysyłkę i inicjalizuje obie tabele FMZ oraz dziennik. Przy wdrożeniu użyj migracji. Dostawę potwierdź dopiero po zatwierdzeniu transakcji odbiorcy. Dla Kafki zastąp lokalny transport przez [KafkaOutboxSender i KafkaInbox](https://github.com/filipmikolajzeglen/fmz-cqrs-persistence/blob/master/README.pl.md#kafka). Kontrakt, subskrypcja i komenda pozostają takie same.

- [OutboxDeliverySpec](src/test/groovy/com/filipmikolajzeglen/example/OutboxDeliverySpec.groovy) symuluje utratę dwóch potwierdzeń i restart aplikacji. Wszystkie trzy dostawy mają ten sam identyfikator korelacji i ten sam identyfikator wiadomości. W bazie są jedna encja, jeden wpis odbioru i jeden wpis dziennika.
- [VideoSpec](src/test/groovy/com/filipmikolajzeglen/example/VideoSpec.groovy) sprawdza uszkodzoną wiadomość, udane ponowienie, wycofanie transakcji zewnętrznej, widoczność zmian z innego połączenia i awarię dostarczenia.

## Kontrola transakcji w przykładzie

W [fmz-example.properties](src/main/resources/fmz-example.properties) ustawiliśmy `fmz.cqrs.jpa.require-transactions=true`. Przy starcie FMZ sprawdza, czy `EntityManager` dołącza do transakcji komendy. Kontrola nie zapisuje encji.

W `VideoSpec` podczas mapowania wyniku `VideoQueryDTO` próbujemy uruchomić `VideoUpdateCommandDTO`. Wstrzyknięty dispatcher zgłasza `CommandInQueryException`. Do PostgreSQL trafia tylko zapytanie odczytujące dane, a opis pozostaje bez zmian. Ta zasada synchronicznych wywołań obowiązuje także wtedy, gdy zapytanie wywołała komenda. Komenda może wznowić zapis po powrocie z `perform`.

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

Pobierz [prezentację HTML po polsku](docs/fmz-cqrs.html) i otwórz plik lokalnie. Profil Spring `client-api` włącza `VideoClientConfiguration` i `VideoApi`. Serwery Spring MVC i gRPC Java udostępniają te same trzy operacje i korzystają ze wspólnej polityki dostępu.

```properties
spring.profiles.active=client-api
fmz.security.clients=clients.yml
fmz.security.vault-proxy=https://vault-proxy.internal:8100
```

Skonfiguruj sekrety zgodnie z [FMZ Security Vault](https://github.com/filipmikolajzeglen/fmz-security-vault) i [clients.yml](clients.yml). Ścieżkę do pliku można podać jako bezwzględną.

| Klient | REST | gRPC | Reguła |
|---|---|---|---|
| `partner-a` | `POST /videos` | — | `operations` + `rest` |
| `partner-b` | — | `Find`, `Update` | `groups` + `grpc` |
| `editor` | `GET /videos`, `PATCH /videos/{id}` | `Find`, `Update` | `commands`, `queries` |
| `reader` | `GET /videos` | — | `rest` |

```java
var dto = VideoQueryDTO.builder()
      .withColumns(Input.of(List.of(VideoColumn.TITLE, VideoColumn.DURATION)))
      .build();
var result = api.findGrpc("partner-b", authorization, dto);
```

`authorization` zawiera pełny nagłówek Bearer. Adapter używa stałej `/video.v1.Videos/Find`. Zmiana na `findRest` dla tego samego klienta spowoduje odmowę. Samo prawo do wyszukiwania nie ogranicza własności rekordów. Zastosuj odpowiednie warunki domenowe przed stronicowaniem.

`VideoClientSpec` uruchamia PostgreSQL, wczytuje ten sam YAML z testowym źródłem sekretów i sprawdza skutki w bazie oraz w Outboxie. `PublicApiSpec` kompiluje publiczne DTO bez klas implementacji. `mvn test` w tym projekcie nie wymaga działającego Vaulta.

### Uruchomienie obu serwerów

`VideoApplication` włącza profil `client-api`. Spring MVC na `127.0.0.1:8080` i gRPC Java na `127.0.0.1:9090` współdzielą dispatcher, bazę i politykę. Poniższe polecenia PowerShell 7 uruchom w katalogu projektu. Wymagają Javy 21, Mavena, Dockera, lokalnych bibliotek FMZ i osobnej sesji terminala na czas próby. Maven generuje klienta i serwer z [videos.proto](src/main/proto/videos.proto).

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

Poczekaj na komunikat `Started VideoApplication`. Używaj tej samej sesji. `create` służy wyłącznie powyższej jednorazowej bazie. Aby użyć Vaulta w nowej sesji, pomiń `local-secrets`, ustaw `FMZ_SECURITY_VAULT_PROXY`, `FMZ_SECURITY_CLIENTS` oraz dane połączenia z bazą. Serwis sprawdza aktualny plik po starcie i odświeża go co 30 sekund po zakończeniu poprzedniego odczytu. Zmiana zmiennej środowiskowej trybu lokalnego wymaga ponownego uruchomienia procesu.

### Żądania HTTP i gRPC

```powershell
$base = 'http://127.0.0.1:8080/videos'
$writer = @{'X-Client-Id'='partner-a'; Authorization="Bearer $env:FMZ_DEMO_PARTNER_A"}
$reader = @{'X-Client-Id'='reader'; Authorization="Bearer $env:FMZ_DEMO_READER"}
$editor = @{'X-Client-Id'='editor'; Authorization="Bearer $env:FMZ_DEMO_EDITOR"}
$row = Invoke-RestMethod $base -Method Post -Headers $writer -ContentType 'application/json' -Body '{"title":"Domowa pizza","duration":12}'
Invoke-RestMethod "${base}?active=true&columns=TITLE,DURATION" -Headers $reader
Invoke-RestMethod "$base/$($row.id)" -Method Patch -Headers $editor -ContentType 'application/json' -Body '{"description":{"value":"Hello"}}'
(Invoke-WebRequest $base -Headers $writer -SkipHttpErrorCheck).StatusCode  # 403
```

W `PATCH /videos/{id}` pole `id` w treści jest opcjonalne i musi być zgodne ze ścieżką. Aby wyczyścić opis, wyślij `{"description":{"value":null}}`. `GET /videos` przyjmuje również `id` oraz `duration`. W żądaniach gRPC pola `optional` rozróżniają brak wartości i `false`, a `clearDescription: {}` usuwa opis.

Do wywołania gRPC z terminala użyj [grpcurl](https://github.com/fullstorydev/grpcurl). Opcja `-expand-headers` pobiera token z otoczenia procesu. Polecenia korzystają z lokalnego kontraktu Protobuf.

```powershell
$rpc = @('-plaintext','-import-path','src/main/proto','-proto','videos.proto','-expand-headers',
         '-H','x-client-id: partner-b','-H','authorization: Bearer ${FMZ_DEMO_PARTNER_B}')
grpcurl @rpc -d '{"active":true,"columns":["TITLE","DURATION"]}' 127.0.0.1:9090 video.v1.Videos/Find
grpcurl @rpc -d '{"title":"Denied","duration":15}' 127.0.0.1:9090 video.v1.Videos/Create
```

Pierwsze wywołanie zwraca projekcję, drugie kończy się `PERMISSION_DENIED`. W konfiguracji przykładowej żaden klient nie ma prawa do `Create` przez gRPC. Test zmienia kopię pliku, sprawdza udany zapis i wycofuje stary token.

| Sytuacja | HTTP | gRPC |
|---|---|---|
| Brak, powtórzenie lub błędna para nagłówków | 401 | `UNAUTHENTICATED` |
| Brak uprawnienia | 403 | `PERMISSION_DENIED` |
| Sekret niedostępny | 503 | `UNAVAILABLE` |
| Błędne dane | 400 | `INVALID_ARGUMENT` |
| Brak obiektu do edycji | 404 | `NOT_FOUND` |

### Ta sama strona w REST i gRPC

Na świeżej bazie wykonaj najpierw powyższe przykłady, żeby mieć „Domową pizzę” i zmienne PowerShell. Dodaj pozostałe cztery filmy tylko raz. [NetworkAuthorizationTest](src/test/java/com/filipmikolajzeglen/example/NetworkAuthorizationTest.java) odtwarza tę próbę bez ręcznego uruchamiania serwera.

```powershell
@(
   '{"title":"Apetyt","duration":5}'
   '{"title":"Próba","duration":3,"active":{"value":false}}'
   '{"title":"Chleb","duration":25}'
   '{"title":"Lemoniada","duration":8}'
) | ForEach-Object {
   Invoke-RestMethod $base -Method Post -Headers $writer -ContentType 'application/json; charset=utf-8' -Body $_
}

$view = "${base}?active=true&maxDuration=12&columns=TITLE&sort=DURATION&direction=DESC&size=2"
$response = Invoke-WebRequest "$view&page=0" -Headers $reader
$response.Content
$response.Headers['X-Total-Elements']
$response.Headers['X-Total-Pages']
Invoke-RestMethod "$view&page=1" -Headers $reader

grpcurl @rpc -d '{"active":true,"maxDuration":12,"columns":["TITLE"],"paging":{"sort":"DURATION","direction":"DESC","page":0,"size":2}}' 127.0.0.1:9090 video.v1.Videos/Find
```

- `maxDuration` to górna granica czasu w pełnych minutach, włącznie z podaną wartością. `duration` wymaga dokładnego dopasowania. Wszystkie podane filtry obowiązują jednocześnie. `active=false` wybiera ukryte filmy. Pominięcie filtra obejmuje oba stany.
- Podanie któregokolwiek z `page`, `size`, `sort`, `direction` w REST lub obiektu `paging` w gRPC włącza stronicowanie. Domyślne wartości to `0`, `20`, `TITLE` i `ASC`. Rozmiar strony musi mieścić się w zakresie 1–100. Numer strony jest nieujemny, a przesunięcie nie może przekroczyć `Integer.MAX_VALUE`. Sortować można według jednego pola z `VideoColumn` w kierunku `ASC` lub `DESC`.
- REST zwraca tablicę filmów i nagłówki `X-Total-Elements` oraz `X-Total-Pages`. Odpowiedź gRPC zawiera pola `total_elements` i `total_pages`. Bez stronicowania oba interfejsy nadal zwracają całą pasującą listę bez liczników. Wygeneruj klienta gRPC z aktualnego [videos.proto](src/main/proto/videos.proto), aby korzystać z nowych pól.

Zakończ próbę i zamknij sesję terminala, aby usunąć zmienne z tymczasowymi danymi.

```powershell
Stop-Process -Id $app.Id
docker stop $db
```

Sam test sieciowy uruchomisz przez `mvn test -Dtest=NetworkAuthorizationTest`. Używa losowych portów, PostgreSQL w Testcontainers i lokalnego dostawcy sekretów. Obejmuje wszystkie 24 kombinacje klienta, metody i kanału oraz testy rotacji, błędów, projekcji, aktualizacji i braku nieuprawnionych wpisów w Outboxie.
