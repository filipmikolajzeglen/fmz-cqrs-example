# ExampleEntity w FMZ

Jedna encja, dwie komendy i jedno zapytanie. Kod wywołań jest w [ExampleEntityUsage.java](src/test/java/com/filipmikolajzeglen/example/ExampleEntityUsage.java). [ExampleEntitySpec](src/test/groovy/com/filipmikolajzeglen/example/ExampleEntitySpec.groovy) uruchamia te przykłady na PostgreSQL i sprawdza SQL.

## Pełna encja albo wybrane kolumny

```java
var full = ExampleEntityQuery.builder()
      .withActive(true)
      .build();

var partial = ExampleEntityQuery.builder()
      .withActive(true)
      .withColumns(List.of(ExampleEntity::getLabel, ExampleEntity::getMinutes))
      .build();

var entities = dispatcher.perform(full, ResultStrategy.all());
var rows = dispatcher.perform(partial, ResultStrategy.all());
```

[ExampleEntityQuery](src/main/java/com/filipmikolajzeglen/example/ExampleEntityQuery.java) przechowuje `id`, `active` i `columns`. Konstruktor kopiuje przekazane kolumny. Pole `columns` ma typ `Optional<Collection<Getter<ExampleEntity, ?>>>`. Getter wskazuje właściwość encji i pozwala łączyć pola różnych typów w jednym zapytaniu.

```java
var query = DatabaseQuery.builder(ExampleEntity.class)
      .optionally().columns(columns)
      .property(ExampleEntity::getId).optionally().equalTo(id)
      .property(ExampleEntity::getActive).optionally().equalTo(active)
      .orderBy(ExampleEntity::getLabel, Order.Direction.ASC)
      .build();

return context.perform(query, resultStrategy);
```

| Wybór kolumn | Wynik |
|---|---|
| Pominięte `withColumns` lub `withColumns(List.of())` | Pełna encja JPA. |
| `withColumns(List.of(ExampleEntity::getLabel, ExampleEntity::getMinutes))` | SQL pobiera `label` i `minutes`. Pozostałe pola są `null`. |
| Powtórzenie pola | Błąd przed wysłaniem SQL. |

Dla stałego wyboru użyj `.select(ExampleEntity::getLabel, ExampleEntity::getMinutes)` albo `.select(getters)` z niepustą kolekcją. Dla opcjonalnego wyboru `.optionally().columns(columns)` pomija brak wartości i pustą kolekcję. `.select(columns)` przyjmuje również `Optional` z tym samym zachowaniem. Jeżeli ten sam builder ma już ograniczenie, pominięcie zachowuje je. Do jego usunięcia służy `selectAll()`. Częściowa encja jest przeznaczona wyłącznie do odczytu. Pola mogą nadal służyć do filtrowania i sortowania, nawet jeśli ich wartości nie są pobierane.

## DTO i assemblery

```java
var created = dispatcher.execute(new ExampleEntityCreateCommandDTO("A", 15, true));
var updated = dispatcher.execute(new ExampleEntityUpdateCommandDTO(created.getId(), "B", 30, false));

var query = ExampleEntityQueryDTO.builder()
      .withActive(false)
      .withColumns(List.of(ExampleEntityColumn.LABEL, ExampleEntityColumn.MINUTES))
      .build();

var rows = dispatcher.perform(query, ResultStrategy.all());
```

[ExampleEntityQueryAssembler](src/main/java/com/filipmikolajzeglen/example/ExampleEntityQueryAssembler.java) zmienia publiczne nazwy na gettery encji. [ExampleEntityDTOAssembler](src/main/java/com/filipmikolajzeglen/example/ExampleEntityDTOAssembler.java) używa `StandardMapper` i jest wspólny dla odczytu oraz obu komend. DTO ma pola typu `Boolean` i `Integer`, więc pominięte pole ma wartość `null` i można je odróżnić od `false` lub `0`. Model DTO ma stały zestaw pól. Serializacja JSON pozostaje po stronie aplikacji.

| Operacja autonomiczna | Assembler wejścia | Co się dzieje |
|---|---|---|
| [ExampleEntityCreateCommand](src/main/java/com/filipmikolajzeglen/example/ExampleEntityCreateCommand.java) | [ExampleEntityCreateCommandAssembler](src/main/java/com/filipmikolajzeglen/example/ExampleEntityCreateCommandAssembler.java) | Tworzy encję i zapisuje ją przez `DatabaseCommand.create`. |
| [ExampleEntityUpdateCommand](src/main/java/com/filipmikolajzeglen/example/ExampleEntityUpdateCommand.java) | [ExampleEntityUpdateCommandAssembler](src/main/java/com/filipmikolajzeglen/example/ExampleEntityUpdateCommandAssembler.java) | Pobiera pełną encję po ID i wywołuje `update`. JPA zapisuje zmianę przy zatwierdzeniu transakcji. |
| [ExampleEntityQuery](src/main/java/com/filipmikolajzeglen/example/ExampleEntityQuery.java) | [ExampleEntityQueryAssembler](src/main/java/com/filipmikolajzeglen/example/ExampleEntityQueryAssembler.java) | Przekazuje wybrane kolumny i opcjonalne filtry do `DatabaseQuery`. |

[ExampleEntity](src/main/java/com/filipmikolajzeglen/example/ExampleEntity.java) pilnuje niepustej etykiety i dodatniej liczby minut przy tworzeniu i zmianie. `@Version` chroni zapis przy równoczesnej modyfikacji. Spring rejestruje assemblery dzięki `@Component` i `@EnableCqrs`. Komendy implementują `execute`, a zapytanie `perform`.

## Uruchomienie

Przygotuj JDK 21, Maven, Docker oraz `fmz-parent:2.0.4`. Po zainstalowaniu bieżących bibliotek FMZ uruchom w katalogu projektu `mvn clean test`. Testcontainers tworzy osobny kontener PostgreSQL 16.

Jeżeli budujesz biblioteki od początku z sąsiednich katalogów, w PowerShellu użyj poniższych poleceń.

```powershell
foreach ($project in 'fmz-cqrs-core','fmz-cqrs-persistence','fmz-cqrs-spring','fmz-assemblers') {
    mvn -f "../$project/pom.xml" clean install
    if ($LASTEXITCODE -ne 0) { throw "Nie udało się zbudować $project" }
}
mvn clean test
```
