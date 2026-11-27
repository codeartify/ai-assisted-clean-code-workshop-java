---
applyTo: "**/*.java"
---

# Software Design

Rules for how methods and types read. Apply them to code you write or change, not as a refactoring of untouched code.
They keep methods flat, named and single-purpose, which also removes deep nesting and complicated boolean
expressions. Favour simplicity (KISS, YAGNI, a single level of abstraction) over SOLID and (GoF) design patterns; apply
those only where they solve a problem you actually have and actually reduce complexity. Refactor only code that tests
cover; if they don't, write tests that pin today's behaviour first.

Each rule line is binding. The full Avoid/Prefer example for every rule is in
`.agents/skills/refactoring/references/examples.md`; read it when you design, refactor or review a change. Rules marked
*(also Sonar)* are enforced by SonarQube too; write the code right, but don't report them twice in a review. Review touched methods against `.agents/skills/refactoring/references/review-checklist.md`. Internal Java signatures within the payment feature may change with callers updated. Preserve the HTTP and cross-feature contracts; report behavioral changes separately.

## Rule order

When rules pull in different directions, apply them in this order:

1. **Move first (T2, T8, T9, T10).** A chain through a type you own becomes a method on the nearest object before anything is
   named. An explaining variable never replaces this move.
2. **Then name (M3, C1, C2).** Name what is left: computed arguments, conversions, I/O, conditions. A move never
   removes a variable that M3 still needs.
3. **Then shape (S1–S8, M4–M8, C6).**

If a case is still unclear, keep the code as it is and raise it in the review.

## Method shape

- **M1 One level of abstraction per method.** A method is a module, the smallest after a variable (then class,
   package, module, application): it groups what belongs together (high cohesion, low coupling). Read it from the
   outside in: the upper steps say *what* happens in domain language, each level down reveals more of *how*. Name each
   step after a human-understandable intention, not after low-level mechanics, even before the concept has a type of
   its own. A step returns at most one result for the next step; building a value and performing I/O with it are
   separate steps. Separate an orchestrator's steps with blank lines. When private steps pile up in one class, move
   them into a domain type (T1, T2) instead of keeping them there.
- **M2 At most two nesting levels.** Leave early with guard clauses. *(also Sonar)*
- **M3 One calculation per line.** Extract an explaining variable right before its first use. No nested calls: an
   argument is a variable, a plain value or a simple getter, never a call that computes, converts or does I/O
   (`f(g(h(x)))` becomes named steps); wrapping a named value (`Optional.of(id)`) is fine. A call to a query without
   arguments whose name states the value it returns reads like a variable and may stay an argument
   (`beratung.eingereichtAt(eingereichtJetzt())`); a call with arguments, a chain, or a gateway or repository call
   stays a named variable. A simple getter is one accessor on something the method holds, never a chain. Never move a
   computation that runs only conditionally (behind `&&`/`||`, in a branch) into a variable before it: it would then
   run when it didn't before. Lines that only build one value (a converted domain value, a request, a command) for the
   rest of a method are a step of their own when they sit below the level of the rest: several intermediate values,
   or details the method's name doesn't speak about. This holds in every method, private steps included. Extract them
   into a query named after that value (M1) or a creation method on the value's type (T3). A single read-and-convert
   pair on the same level as its use may stay inline. The receiving domain type keeps taking the domain type, never
   the raw value it is built from.
- **M4 One-line ternaries only.** A ternary fits on one line and chooses between two simple values; otherwise use
   `if`/`else` or a named variable or method.
- **M5 Name magic values** as a constant, enum or explaining variable; `0`/`1` loop bounds and log or user texts stay.
   *(also Sonar)*
- **M6 Queries don't change state.** If both are needed, split into a query and a command; the caller calls both.
- **M7 Compute in the narrowest scope.** Declare a value inside the branch that uses it, after the guards that may make
   it unnecessary. Never read, load, merge or build something before an `if` or early `return` that leaves it unused.
   In a refactoring, moving such a call into its branch skips I/O and failures on paths that never needed it; state
   that change explicitly.
- **M8 No pass-through methods.** A method whose body only forwards to one other call adds a name, not a concept;
   inline it. Keep a wrapper only when its name states a domain concept the callee doesn't, or it hides awkward
   arguments. An annotation (e.g. `@WithSpan`, `@Transactional`) justifies a wrapper only on a method its interceptor
   actually reaches: not on `private` or self-invoked methods.

```java
// Avoid
var invoices = printer.print(orders);
orders.forEach(order -> invoices.lineFor(order.number()));
orders.forEach(order -> gateway.submit(order.number(), repository.readVersion(order.number())));
// Prefer
var invoices = printer.print(orders);

checkEveryOrderInvoiced(orders, invoices);

submitEach(orders);
```

## Conditions

- **C1 Affirmative, domain-named predicates** (`isLeaf()`, not `!hasChildren()`); never negate a negation.
- **C2 Name compound conditions** in a predicate method that states the intention. A condition that builds an object
   and checks it, or negates a call result, is compound (`isUngueltigerVersicherungsnehmer(partner)`).
- **C3 No boolean parameters.** Use two methods, an enum or a named constant; pass the domain type, not its boolean.
- **C4 The caller decides whether an optional step runs.** A step whose input can legitimately be missing doesn't take
   it as nullable only to return early; the caller skips it. Checks for invalid input or preconditions stay in the
   method as guard clauses (M2, C5).
- **C5 Name checks that only throw** `ensureXOrThrow`.
- **C6 Branch only on what differs.** An `if`/`else` (or early `return`) holds only what actually differs between the
   cases. When the branches repeat the same calls (the same constructor, factory, gateway call or return) and differ
   only in one value, the condition decides that value alone: extract it into a query named after the value (M1), and
   run the shared steps once after it. Before writing a second branch, diff it against the first; everything they share
   moves out of the `if`. Branches that genuinely run different steps stay branches.

```java
// Avoid
printInvoices(orders, request.isPrintRequired());
createFile(path, true);
// Prefer
printInvoices(orders, request);
createReadOnlyFile(path);
```

```java
// Avoid
if (request.getVoucherCode() == null) {
   return orderFactory.create(new OrderLine(product, quantity));
}
return orderFactory.create(new OrderLine(product, quantity, voucherCode(request.getVoucherCode())));
// Prefer
var voucherCode = toVoucherCode(request.getVoucherCode());
var orderLine = new OrderLine(product, quantity, voucherCode);
return orderFactory.create(orderLine);
```

## Streams, Optionals and collections

- **S1 One stream, one result.** A loop that yields several results becomes one named method per result. Exception:
   keep one loop when each extra pass is expensive (e.g. an external call per element), with a comment saying why.
- **S2 Collect, don't fill from outside.** `collect`/`toList` and `flatMap`, combine with `addAll`; no `void` method
   that fills a collection or object passed in.
- **S3 Filter and map before `forEach`.** `forEach` only performs the final side effect; no `stream().forEach` where a
   loop or `collection.forEach` says the same.
- **S4 One operation per line, one call per step.** Method references or single calls; no block lambdas, inline
   constructors or lambdas stored in variables. A lambda body follows M3 too: if it needs more than one call, extract a
   method and pass its reference. A terminal `ifPresent` whose lambda only throws (`x -> { throw …; }`) is allowed; it
   is a guard written as a pipeline.
- **S5 Readable Optionals.** `Optional` only as a return value, never as a field or parameter (use an overload or
   `@Nullable`). Prefer `map`, `filter`, `or`, `orElse`, `orElseGet` and `ifPresent` with method references or single
   calls; such a chain stays a chain, whatever its length. Unwrap with an `isEmpty()` guard and `orElseThrow()` only when
   a step needs logic (a condition, a negation, more than one call). Never test presence and then use the `Optional`
   anyway (`isPresent()` + `get()`/`map`).
- **S6 Telling lambda parameter names** (`order`, not `o`). The lambda's form (types, parentheses, braces) is left to
   the formatter. *(also Sonar)*
- **S7 No `Stream` in signatures.** A method never takes or returns a `Stream`; it takes and returns real types: a
   collection, a first-class collection (T9), an `Optional` or a single value. A stream is a pipeline inside one method,
   started and finished there. A helper that several queries would finish differently becomes a method returning a
   `List`, or the queries move into a first-class collection, one method per result.
- **S8 No generic functional types in signatures.** Our own methods never take, store or return a generic functional
   type from `java.util.function` (`Consumer`, `Function`, `Supplier`, `Predicate`, `BiFunction`, …). Passing
   behaviour is fine when it has a domain type of its own, e.g. a port or a domain interface, even if it has a single
   method — but only between services and factories; domain objects take data, not ports (T10). A first-class
   collection offers methods named after an intention (`getVeralteteAngebote()`, `hatMehrere()`),
   not generic delegations to its values (`forEach(Consumer)`, `map(Function)`, `filter(Predicate)`); the caller
   iterates the values it gets or asks a named method. Lambdas and method references stay fine as arguments to JDK and
   library APIs (`stream().filter(...)`, `Optional.map(...)`, `Set.forEach(...)`).

```java
// Avoid
orders.forEach(order -> {
   if (order.isOpen()) {
      gateway.submit(order.number(), repository.readVersion(order.number()));
   }
});
// Prefer
orders.stream()
      .filter(Order::isOpen)
      .forEach(this::submit);
```

## Types and responsibilities

- **T1 Records for clumps, tiny types for values.** Parameters travelling together become a record with a domain name;
   methods sharing the same parameters reveal a concept the code doesn't name yet. Start the record private; make it
   public only once it carries behaviour or is used elsewhere.
- **T2 Move behaviour to the data it uses; no anemic domain model.** Domain objects carry their behaviour, services
   only orchestrate. After every extraction (M1), check each private method for a better home (Emerging Design): wrap
   the state it really uses in a domain class if needed, move the method there as public, drop parameters it no longer
   needs. Never across a layer boundary.
- **T3 Creation methods for conversions** on the target type, domain types only (DTO/entity conversion stays in a
   mapper). Merge copies only when their callers change for the same reason. One named factory method per purpose
   instead of callers assembling the same arguments. A creation step that needs I/O (clock, gateway) stays a private
   query in the orchestrating service; a separate factory only once several callers assemble the same value (T7).
   A first-class collection derived from another collection's elements owns that derivation: it gets a
   `from(sourceElements)` creation method that selects and converts (`MutierbareAngebote.from(angebote)`), and its plain
   factory becomes non-public so no caller can build it from unselected elements. When the target's module cannot see
   the source type (a shared-kernel type such as `AngebotNummern`), the source collection converts instead.
- **T4 No temporary fields.** A field valid only after another call is a hidden side channel; pass the value instead.
- **T5 Composition over inheritance.** Inherit only for polymorphic behaviour; reuse code through a field.
- **T6 Polymorphism over type switches, only when it pays off.** Keep a `switch` until polymorphism is clearly simpler;
   only a type switch that repeats across methods and selects real strategies becomes polymorphism.
- **T7 No speculative abstractions** without a second use today. A one-implementation interface is right only across a
   layer boundary (a port implemented by an adapter); architectural styles are not affected.
- **T8 Ask the nearest object (Law of Demeter).** Call methods only on what a method holds: fields, parameters, local
   variables and objects it creates. Never call a method on the result of another call (`a.getB().doC()`,
   `vorhaben.pruefung().police()`); fluent pipelines (streams, `Optional`, builders) are the exception. For a type you
   own, including a private record, give the nearest object a query or command named after the concept
   (`vorhaben.grundversicherungspolice()`, `angebot.setRabattgebendePolice(..)`), delegating one level per type. For a
   type you cannot change (another module's API, generated or library DTOs), assign the reached value to an explaining
   variable named after the concept; then the chain is off the argument list (M3). Unwrapping a tiny type
   (`getValue()`) is reserved for adapters and mappers towards a foreign API; inside domain and application code,
   overload the callee for the tiny type instead.
- **T9 First-class collections.** A collection of domain values that the code queries (filter, find, count, first,
   size or emptiness checks) becomes a domain type wrapping it, named after the concept (`Angebote`,
   `AngebotNummern`), and the queries move into it as methods named after their intention (`hatMehrere()`,
   `findAngebotNrFuer(personNr)`, `getErste()`). Callers then ask the collection instead of streaming over a raw `List`
   or `Set`. Reuse an existing wrapper before creating one; create it where the collection enters the code you own (a
   gateway, repository or factory result) and pass the wrapper on. A raw collection stays only where nothing is asked
   of it beyond iterating or passing it on. Name the collection after the type it wraps (`AngebotHeaders` for
   `AngebotHeader`), not after a broader concept. A collection that crosses a port or public method as a domain concept
   (an event's content, a request's items) is a first-class collection too, even if nobody queries it. Before writing a
   stream over a collection, look for an existing first-class collection of its element type and add the method there.
- **T10 Domain objects stay plain Java objects.** Aggregates, entities, value objects, tiny types and first-class
   collections take only data: domain values and other domain objects. They never take, store or call a gateway,
   repository, service, validator, clock or other infrastructure-backed collaborator. The service (application or
   domain service) reads what the decision needs through its ports, hands the data to the domain objects, and they
   decide (Clean Architecture: services coordinate, entities decide). When a decision needs data per element, the
   service reads it into a domain value (e.g. `AktuellePartnerdaten` per `AngebotNr`) and passes that in. Existing
   code that passes a service into a domain object (e.g. `validiereAbschluss(…, ValidationService)`) stays as it is;
   new and touched code follows this rule.

```java
// Avoid
void ship(OrderNumber number, String street, String zipCode, String city)
// Prefer
record ShippingAddress(Street street, ZipCode zipCode, City city) {}
void ship(OrderNumber number, ShippingAddress address)
```

```java
// Avoid (in OrderService)
BigDecimal total(Order order) {
   return order.lines().stream()
         .map(OrderLine::price)
         .reduce(ZERO, BigDecimal::add);
}
// Prefer (in Order)
BigDecimal total() {
   return lines.stream()
         .map(OrderLine::price)
         .reduce(ZERO, BigDecimal::add);
}
```
