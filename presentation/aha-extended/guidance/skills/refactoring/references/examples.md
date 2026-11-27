# Software Design — full examples

The complete Avoid/Prefer example for every rule in `.github/instructions/software-design.instructions.md`. Load this
file when writing or reviewing a design change; the rule IDs match.


Rules for how methods and types read. Apply them to code you write or change, not as a refactoring of untouched code.
They keep methods flat, named and single-purpose, which also removes deep nesting and complicated boolean
expressions. The rule line is binding; the examples illustrate it, so don't copy their shape where it doesn't fit.
Favour simplicity (KISS, YAGNI, a single level of abstraction) over SOLID and (GoF) design patterns; apply those only
where they solve a problem you actually have and they actually reduce complexity rather than increasing it.
Refactor only code that tests cover; if they don't, write tests that pin today's behaviour first.

## Method shape

### M1 — One level of abstraction per method
A method is a module, the smallest after a variable (then class, package, module, application): it groups what belongs
together (high cohesion, low coupling). Read it from the outside in: the upper steps say *what* happens in domain
language, each level down reveals more of *how*. Name each step after a human-understandable intention, not after
low-level mechanics, even before the concept has a type of its own. A step returns at most one result for the next
step; building a value and performing I/O with it are separate steps. Separate an orchestrator's steps with blank
lines. When private steps pile up in one class, move them into a domain type (T1, T2). *Prevents:* mixed abstraction
levels, long method.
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

### M2 — At most two nesting levels
Leave early with guard clauses instead of nesting. *(also Sonar)* *Prevents:* deeply nested control flow.
```java
// Avoid
if (order.isOpen()) {
   if (order.hasLines()) {
      order.lines().forEach(this::reserve);
   }
}
// Prefer
if (order.isClosed() || order.isEmpty()) {
   return;
}
order.lines().forEach(this::reserve);
```

### M3 — One calculation per line
Extract an explaining variable, declared right before its first use. No nested calls: an argument is a variable, a
plain value or a simple getter, never a call that computes, converts or does I/O; `f(g(h(x)))` becomes named steps.
Wrapping a named value (`Optional.of(id)`) is fine. A call to a query without arguments whose name states the value it
returns reads like a variable and may stay an argument (`order.submittedAt(submittedNow())`); a call with arguments, a
chain, or a gateway or repository call stays a named variable. A simple getter is one accessor on something the
method holds, never a chain. Never move a computation that runs only conditionally (behind `&&`/`||`, in a branch)
into a variable before it: it would then run when it didn't before. Lines that only build one value (a converted
domain value, a request, a command) for the rest of a method are a step of their own when they sit below the level of
the rest: several intermediate values, or details the method's name doesn't speak about. This holds in every method,
private steps included. Extract them into a query named after that value (M1) or a creation method on the value's
type (T3). A single read-and-convert pair on the same level as its use may stay inline. The receiving domain type
keeps taking the domain type, never the raw value it is built from. *Prevents:* dense expressions, distant
temporaries, hidden I/O, conversion pipelines in an orchestrator.
```java
// Avoid
var numbers = OrderNumbers.from(orders);
archive(orders);
invoice(customer, numbers, pricing.discounted(total, customer.discount()));
return Optional.of(archiveGateway.store(pdfGateway.merge(documents)));
// Prefer
archive(orders);

var numbers = OrderNumbers.from(orders);
var discountedTotal = pricing.discounted(total, customer.discount());
invoice(customer, numbers, discountedTotal);

var merged = pdfGateway.merge(documents);
var archiveId = archiveGateway.store(merged);
return Optional.of(archiveId);
```
```java
// Avoid — a conversion pipeline in an orchestrator, one level below its neighbours
var now = clock.now();
var submittedAt = SubmittedAt.of(now);
order.submittedAt(submittedAt);
order.confirm();
// Prefer — a query named after the value reads like a variable; Order keeps taking the domain type
order.submittedAt(submittedNow());
order.confirm();

private SubmittedAt submittedNow() {
   var now = clock.now();
   return SubmittedAt.of(now);
}
```
```java
// Avoid — a private step that builds a request and uses it
private boolean isBlocked(CustomerReference reference) {
   var customerNumber = reference.getCustomerNumber();
   var today = clock.today();
   var request = new ReadCustomerRequest(customerNumber, today);
   var customer = customerGateway.read(request);
   return customer.isBlocked();
}
// Prefer — building the request is a step inside the step
private boolean isBlocked(CustomerReference reference) {
   var request = createReadCustomerRequest(reference);
   var customer = customerGateway.read(request);
   return customer.isBlocked();
}

private ReadCustomerRequest createReadCustomerRequest(CustomerReference reference) {
   var customerNumber = reference.getCustomerNumber();
   var today = clock.today();
   return new ReadCustomerRequest(customerNumber, today);
}
// Fine — one read-and-convert pair on the same level as its use stays inline
private void refreshAddress(OrderNumber orderNumber) {
   var version = readVersion(orderNumber);
   var commonVersion = version.toCommonVersion();
   addressGateway.refresh(orderNumber, commonVersion);
}
```

### M4 — One-line ternaries only
A ternary fits on one line and chooses between two simple values (`isPaid() ? "paid" : "open"`); otherwise use
`if`/`else` or a named variable or method. *Prevents:* unreadable multi-line conditionals.
```java
// Avoid
return order.isPrintable() ? Optional.of(printer.print(order)) : Optional.empty();
// Prefer
if (order.isPrintable()) {
   return Optional.of(printer.print(order));
} else {
   return Optional.empty();
}
```

### M5 — Name magic values
A number or string whose meaning isn't obvious becomes a named constant, enum or explaining variable. `0`/`1` as
loop bounds and log or user-facing texts stay inline. *(also Sonar)* *Prevents:* magic number, magic string.
```java
// Avoid
if (order.lines().size() > 50) {
// Prefer
private static final int MAX_LINES_PER_PARCEL = 50;

if (order.lines().size() > MAX_LINES_PER_PARCEL) {
```

### M6 — Queries don't change state
A method that answers a question (`is…`, `has…`, `get…`, `validate…`) changes no state. If both are needed, split it
into a query and a command and let the caller call both. *Prevents:* hidden side effect.
```java
// Avoid
boolean isValid(Order order) {
   if (order.isEmpty()) {
      order.markInvalid();
      return false;
   }
   return true;
}
// Prefer
if (order.isEmpty()) {
   order.markInvalid();
}
```

### M7 — Compute in the narrowest scope
Declare a value inside the branch that uses it, after the guards that may make it unnecessary. A value computed before
an `if` or an early `return` that leaves it unused costs I/O, may throw on a path that never needed it, and makes the
reader look for a use that isn't there. When a refactoring moves such a call into its branch, the skipped work and
failures on the other paths are a behaviour change: say so. *Prevents:* wasted work, misleading data flow.
```java
// Avoid
var customer = customers.read(order.customerId());
if (order.isPaid()) {
   mailer.sendReceipt(customer, order);
}
// Prefer
if (order.isPaid()) {
   var customer = customers.read(order.customerId());
   mailer.sendReceipt(customer, order);
}
```

### M8 — No pass-through methods
A method whose body only forwards to one other call, with the same arguments, adds a name but no concept: the reader
jumps one level deeper to find nothing. Inline it. Keep a wrapper only when its name states a domain concept the callee
doesn't express, or when it hides arguments the callers shouldn't assemble. An interceptor annotation (`@WithSpan`,
`@Transactional`, `@Retry`) justifies a wrapper only where the interceptor actually runs; CDI proxies don't intercept
`private` or self-invoked methods. Check every private method after an extraction: did it become a pass-through?
*Prevents:* middle-man methods, lazy methods, annotations that silently do nothing.
```java
// Avoid
private Archive store(List<Document> documents) {
   var merged = merge(documents);
   return archiveGateway.store(merged);
}

@WithSpan
private MergedDocument merge(List<Document> documents) {   // private: the span never starts
   return pdfGateway.merge(documents);
}
// Prefer
private Archive store(List<Document> documents) {
   var merged = pdfGateway.merge(documents);
   return archiveGateway.store(merged);
}
```

## Conditions

### C1 — Affirmative, domain-named predicates
Ask the positive question in domain language (`isLeaf()`, not `!hasChildren()`); never negate a negation.
*Prevents:* negative conditions.
```java
// Avoid
if (!customer.isNotActive() && !order.hasLines()) {
// Prefer
if (customer.isActive() && order.isEmpty()) {
```

### C2 — Name compound conditions
A compound boolean expression becomes a predicate method that names the intention. A condition that builds an object
and checks it, or negates a call result, is compound too. *Prevents:* complicated boolean expression.
```java
// Avoid
if (request.isPrintRequired() && !orders.isEmpty()) {
if (!creditRule(customer, date).isSatisfiedBy(order)) {
// Prefer
if (shouldPrint(orders, request)) {
if (exceedsCreditLimit(order)) {

private static boolean shouldPrint(List<Order> orders, PrintRequest request) {
   return request.isPrintRequired() && !orders.isEmpty();
}
```

### C3 — No boolean parameters
Use two methods, an enum or a named constant. Pass the domain type, not the boolean unwrapped from it.
*Prevents:* flag argument.
```java
// Avoid
printInvoices(orders, request.isPrintRequired());
createFile(path, true);
// Prefer
printInvoices(orders, request);
createReadOnlyFile(path);
```

### C4 — The caller decides whether an optional step runs
A step whose input can legitimately be missing doesn't take it as nullable only to return early; the caller skips it.
Checks for invalid input or preconditions stay in the method as guard clauses (M2, C5). *Prevents:* hidden no-op
branch, nullable parameter.
```java
// Avoid
void sendConfirmation(Order order, @Nullable Confirmation confirmation) {
   if (confirmation == null) {
      return;
   }
   mailer.send(order, confirmation);
}
// Prefer
if (confirmation != null) {
   sendConfirmation(order, confirmation);
}
```

### C5 — Name checks that only throw
A call made only for the exception it may throw gets a name that says so: `ensureXOrThrow`. *Prevents:* hidden check.
```java
// Avoid
orders.forEach(order -> invoices.lineFor(order.number()));
// Prefer
ensureEveryOrderInvoicedOrThrow(orders, invoices);
```

### C6 — Branch only on what differs
An `if`/`else` (or early `return`) holds only what actually differs between the cases. When the branches repeat the
same calls (the same constructor, factory, gateway call or return) and differ only in one value, the condition decides
that value alone: extract it into a query named after the value (M1), and run the shared steps once after it. Before
writing a second branch, diff it against the first; everything they share moves out of the `if`. Branches that
genuinely run different steps stay branches. *Prevents:* duplicated code in branches, a condition that hides what it
really decides.

In the Avoid version the `if` seems to decide between two ways of creating an order, but both branches build the same
`OrderLine` and call the same factory; the only real difference is whether a `VoucherCode` exists. The Prefer version
puts the `if` where that difference lives, in the conversion, and creates the line once.
```java
// Avoid
var product = productNr(request.getProductNr());
var quantity = quantity(request.getQuantity());
if (request.getVoucherCode() == null) {
   return orderFactory.create(new OrderLine(product, quantity));
}
return orderFactory.create(new OrderLine(product, quantity, voucherCode(request.getVoucherCode())));
// Prefer
var product = productNr(request.getProductNr());
var quantity = quantity(request.getQuantity());
var voucherCode = toVoucherCode(request.getVoucherCode());
var orderLine = new OrderLine(product, quantity, voucherCode);
return orderFactory.create(orderLine);

private static @Nullable VoucherCode toVoucherCode(@Nullable String code) {
   if (code != null) {
      return voucherCode(code);
   }
   return null;
}
```

## Streams, Optionals and collections

### S1 — One stream, one result
A loop that yields several results becomes one named method per result. Exception: keep one loop when each extra pass
is expensive (e.g. an external call per element), with a comment saying why. *Prevents:* loop doing too much.
```java
// Avoid
for (var order : orders) {
   if (order.isOpen()) {
      open.add(order);
   }
   total = total.add(order.total());
}
// Prefer
var open = openOrders(orders);
var total = totalOf(orders);
```

### S2 — Collect, don't fill from outside
Use `collect`/`toList`, not `add` inside `forEach`; flatten nested collections with `flatMap`; combine results with
`addAll`. The same holds for methods: no `void` method that fills a collection or object passed in; return the result.
*Prevents:* collecting parameter, output parameter.
```java
// Avoid
customers.forEach(customer -> allOrders.addAll(customer.orders()));
// Prefer
var orders = customers.stream()
      .map(Customer::orders)
      .flatMap(List::stream)
      .toList();
allOrders.addAll(orders);
```

### S3 — Filter and map before `forEach`
`forEach` only performs the final side effect, where no `collect` fits. Don't write `stream().forEach` where a
for-each loop or `collection.forEach` says the same: streams are for readability, not novelty. *Prevents:* logic
hidden in a loop.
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

### S4 — One operation per line, one call per step
Put each stream operation on its own line. Each `filter`/`map` step is a method reference or one call; no block
lambdas, no inline constructors, no lambdas stored in variables: name a method instead. A lambda body follows M3 too:
if it needs more than one call, extract a method and pass its reference. A terminal `ifPresent` whose lambda only
throws (`x -> { throw …; }`) is allowed; it is a guard written as a pipeline. *Prevents:* anonymous logic.
```java
// Avoid
Function<Order, InvoiceLine> toLine = order -> new InvoiceLine(order.number(), order.total());
return orders.stream().map(toLine).toList();
// Prefer
return orders.stream()
      .map(this::toInvoiceLine)
      .toList();
// Fine: a lambda that only throws
order.blockingReason()
      .ifPresent(reason -> {
         throw orderBlocked(order.number(), reason);
      });
```

### S5 — Readable Optionals
Use `Optional` only as a return value, never as a field or parameter (use an overload or `@Nullable`). Prefer `map`,
`filter`, `or`, `orElse`, `orElseGet` and `ifPresent` with method references or single calls; such a chain stays a
chain, whatever its length. Unwrap with an `isEmpty()` guard and `orElseThrow()` only when a step needs logic (a
condition, a negation, more than one call). Never test presence and then use the `Optional` anyway (`isPresent()` +
`get()`/`map`). *Prevents:* unreadable Optional chains, Optional parameters.
```java
// Avoid
return order.deliveryAddress()
      .filter(address -> !address.zip().isBlank())
      .map(address -> regions.of(address.zip()))
      .map(Region::carrier)
      .orElseGet(this::defaultCarrier);
if (express.isPresent()) {
   return express.map(Carrier::ofExpress);
}
return standardCarrier();
// Prefer: method references and single calls, any length
return order.deliveryAddress()
      .map(Address::zip)
      .filter(not(String::isBlank))
      .map(regions::of)
      .map(Region::carrier)
      .orElseGet(this::defaultCarrier);
return express.map(Carrier::ofExpress)
      .or(this::standardCarrier);
// Prefer: a step needs logic, so unwrap with a guard
var address = order.deliveryAddress();
if (address.isEmpty()) {
   return defaultCarrier();
}
return carrierFor(address.orElseThrow());
```

### S6 — Telling lambda parameter names
Name lambda parameters after what they hold (`order`, not `o`). The lambda's form (parameter types, parentheses,
braces) is left to the formatter. *(also Sonar)* *Prevents:* cryptic lambdas.
```java
// Avoid
.filter(o -> o.isFrom(customer))
// Prefer
.filter(order -> order.isFrom(customer))
```

### S7 — No `Stream` in signatures
A method never takes or returns a `Stream`. It takes and returns real types: a collection, a first-class collection
(T9), an `Optional` or a single value. A stream is a pipeline inside one method, started and finished there; passed
around, it hides whether it was already consumed, can be finished only once and leaves the reader guessing what it
holds. A helper that several queries would finish differently returns a `List`, or the queries move into a
first-class collection, one method per result. *Prevents:* half-built pipelines across methods, single-use values,
`IllegalStateException` on a consumed stream.
```java
// Avoid
private Stream<Order> openOrders() {
   return orders.stream()
         .filter(Order::isOpen);
}

boolean hasOpenExpressOrder() {
   return openOrders().anyMatch(Order::isExpress);
}

void ship(Stream<Order> orders) {
// Prefer: the queries live in the first-class collection, one method per result
boolean hasOpenExpressOrder() {
   return orders.stream()
         .filter(Order::isOpen)
         .anyMatch(Order::isExpress);
}

void ship(Orders orders) {
```

### S8 — No generic functional types in signatures
Our own methods never take, store or return a generic functional type from `java.util.function` (`Consumer`,
`Function`, `Supplier`, `Predicate`, `BiFunction`, …). Behaviour may be passed when it has a domain type of its own,
such as a port or a domain interface, even with a single method. A first-class collection offers methods named after an
intention, not generic delegations to its values; the caller iterates the values it gets or asks a named method.
Lambdas and method references stay fine as arguments to JDK and library APIs. *Prevents:* anonymous behaviour hidden
behind generic signatures, collections that only forward to their values.
```java
// Avoid (in OrderNumbers)
public void forEach(Consumer<OrderNumber> action) {
   values.forEach(action);
}
// Avoid (in a service)
Invoice createInvoice(Order order, Function<Order, Price> pricing)
// Prefer — the caller iterates the values it gets, or the collection answers a named question
openOrders.getValues()
      .forEach(this::submit);
if (openOrders.hasSeveral()) {
   log.warn("Several open orders");
}
// Prefer — behaviour passed with a domain type of its own (a port)
Invoice createInvoice(Order order, PricingGateway pricingGateway)
``````

## Types and responsibilities

### T1 — Records for clumps, tiny types for values
Parameters or primitives that travel together become a record with a domain name; domain values become tiny types.
Two or more methods taking the same parameters reveal a concept the code doesn't name yet: wrap them in a record and
move the behaviour that uses them into it. Start such a record private in the class that needs it; make it public
only once it carries behaviour or is used elsewhere, i.e. it is a real domain concept, not just a parameter container.
*Prevents:* data clump, long parameter list, primitive obsession, hidden domain concepts.
```java
// Avoid
void ship(OrderNumber number, String street, String zipCode, String city)
// Prefer
record ShippingAddress(Street street, ZipCode zipCode, City city) {}
void ship(OrderNumber number, ShippingAddress address)
```

### T2 — Move behaviour to the data it uses; no anemic domain model
Domain objects carry their behaviour, services only orchestrate. A helper that only uses one parameter's data moves to
that parameter's type as a domain method. After every extraction (M1), check each private method for a better home
(Emerging Design): find the state it really uses, wrap that state in a domain class if none exists yet, move the method
there as public and drop parameters it no longer needs. Never move it across a layer boundary or into a class it must
not depend on. *Prevents:* feature envy, anemic domain model.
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

### T3 — Creation methods for conversions
A conversion between domain types becomes a static creation method on the target type, replacing every copy. It
returns exactly its own type and takes domain types only; DTO or entity conversion stays in a mapper. Merge copies
only when their callers change for the same reason; code that is equal by coincidence stays duplicated, or the merged
version soon grows flags. When every caller builds a factory's arguments the same way, give the factory one named
creation method per purpose (`newCancellationInvoice(order)`, not `newInvoice(order, CANCELLATION, …)`). A creation
step that needs I/O (reading the clock, calling a gateway) stays a private query in the orchestrating service
(`submittedNow()`, see M3); a separate factory class only once several callers assemble the same value (T7).
A first-class collection derived from another collection's elements owns that derivation: it gets a
`from(sourceElements)` creation method that selects and converts, and its plain factory becomes non-public so no caller
can build it from unselected elements. When the target's module cannot see the source type (a shared-kernel type), the
source collection converts instead.
*Prevents:* duplicated conversion, layer leak, premature deduplication, argument assembly at every call site, a
collection built from elements it would not accept.
```java
// Avoid
var numbers = new OrderNumbers(orders.stream()
      .map(Order::number)
      .collect(toSet()));
// Prefer
var numbers = OrderNumbers.from(orders);

// Avoid (in Orders: the source selects, the target's public factory accepts anything)
public OpenOrders getOpen() {
   var open = values.stream()
         .filter(Order::isOpen)
         .toList();
   return OpenOrders.openOrders(open);
}
// Prefer (OpenOrders decides which orders it holds; openOrders(..) is package-private)
public OpenOrders getOpen() {
   return OpenOrders.from(values);
}
```

### T4 — No temporary fields
A field that is valid only after another command has been called. The class's lifecycle is not the same as the field's. 
This can function as a hidden side channel to pass data between methods, but caller may not be aware of it. 
Instead, calculate a value in one method and pass it as a parameter to another. *Prevents:* temporary field.
```java
// Avoid
private BigDecimal total;

void invoice(Order order) {
   calculateTotal(order);
   print(order, total);
}
// Prefer
void invoice(Order order) {
   var total = order.total();
   print(order, total);
}
```

### T5 — Composition over inheritance
Inherit only for polymorphic behaviour, where the subclass overrides something and is used through the parent. To
reuse code, hold the other class as a field. *Prevents:* unnecessary inheritance, deep hierarchies, refused bequest.
```java
// Avoid
class InvoicePrinter extends PdfRenderer {
   void print(Invoice invoice) { render(invoice.toDocument()); }
}
// Prefer
class InvoicePrinter {
   private final PdfRenderer renderer;
   void print(Invoice invoice) { renderer.render(invoice.toDocument()); }
}
```

### T6 — Polymorphism over type switches, only when it pays off
Keep a `switch` until polymorphism is clearly simpler; it must be justified, because it adds complexity too. Only a
`switch` or `if` cascade on a type that repeats across methods and selects real strategies becomes polymorphism: an
enum with behaviour, a sealed interface or a map. A single mapping `switch` stays. *Prevents:* simulated polymorphic
behaviour, over-engineering.
```java
// Avoid (repeated in fee(), deliveryDays(), label())
return switch (type) {
   case STANDARD -> base;
   case EXPRESS -> base.multiply(EXPRESS_FACTOR);
};
// Prefer
return shippingMethod.fee(base);
```

### T7 — No speculative abstractions
No interface, abstract class, parameter or configuration without a second use today. An interface with one
implementation is right only where it crosses a layer boundary (a port implemented by an adapter). In general, this 
applies to software design within a layer and that does not touch architectural styles like hexagonal architecture.
*Prevents:* speculative generality, lazy class.
```java
// Avoid (one implementation, same layer)
interface DiscountPolicy { BigDecimal discountFor(Customer customer); }
class DiscountPolicyImpl implements DiscountPolicy { … }
// Prefer
class DiscountPolicy { BigDecimal discountFor(Customer customer) { … } }
```

### T8 — Ask the nearest object (Law of Demeter)
A method calls methods only on what it holds: its fields, its parameters, its local variables and objects it creates.
It never calls a method on the result of another call. Every chain `a.getB().getC()` exposes how `a` is built, so a
change inside `a` ripples to every caller; inside an argument list it also forces the formatter to break the call
apart. Fluent pipelines (streams, `Optional`, builders) are the exception. Unwrapping a tiny type (`getValue()`) is
reserved for adapters and mappers towards a foreign API; inside domain and application code, overload the callee for
the tiny type (`ersteller(Bearbeiter)`, not `ersteller(auftrag.bearbeiter().getValue())`).

- **Type you own** (also a private record): give the nearest object a query or command named after the concept the
   caller needs, and let each type delegate one level down. An explaining variable alone would only name the chain.
- **Type you cannot change** (another module's API, generated or library DTOs, framework records): assign the reached
   value to an explaining variable named after the concept, right before its use (M3). That is the accepted fallback.

*Prevents:* message chains, inappropriate intimacy, exposed internals, wrapped argument lists.
```java
// Avoid
var validFrom = contract.getIdAttributes()
      .getValidity()
      .getFrom();
order.getContent()
      .setDiscount(discount);
shipping.send(request.getCustomer().getAddress());          // DTO from another module
// Prefer — owned types answer themselves (Contract → IdAttributes → Validity)
var validFrom = contract.getValidFrom();
order.setDiscount(discount);
// Prefer — foreign DTO: name the reached value, then use it
var customer = request.getCustomer();
var deliveryAddress = customer.getAddress();
shipping.send(deliveryAddress);
```

### T9 — First-class collections
A collection of domain values that the code queries becomes a domain type wrapping it, named after the concept, and
the queries move into it as methods named after their intention. Callers ask the collection instead of streaming over
a raw `List` or `Set`. Reuse an existing wrapper before creating one; create it where the collection enters the code
you own (a gateway, repository or factory result) and pass the wrapper on. A raw collection stays only where nothing is
asked of it beyond iterating or passing it on. Name the collection after the type it wraps (`AngebotHeaders` for
`AngebotHeader`), not after a broader concept. A collection that crosses a port or public method as a domain concept
(an event's content, a request's items) is a first-class collection too, even if nobody queries it. Before writing a
stream over a collection, look for an existing first-class collection of its element type and add the method there.
*Prevents:* primitive obsession for collections, the same stream query
repeated in several services, data clumps around a collection.
```java
// Avoid (in OrderService)
var orders = orderGateway.readOrders(customerNumber);
var openOrderNumbers = orders.stream()
      .filter(order -> Objects.equals(customerNumber, order.customerNumber()))
      .filter(Order::isOpen)
      .map(Order::number)
      .toList();
if (openOrderNumbers.size() > 1) {
   log.warn("Several open orders for {}", customerNumber);
}
return openOrderNumbers.stream()
      .findFirst();
// Prefer (Orders wraps the list, the gateway returns it)
var orders = orderGateway.readOrders(customerNumber);
var openOrders = orders.openOrdersOf(customerNumber);
if (openOrders.hasSeveral()) {
   log.warn("Several open orders for {}", customerNumber);
}
return openOrders.findFirstNumber();
```

### T10 — Domain objects stay plain Java objects
Aggregates, entities, value objects, tiny types and first-class collections take only data: domain values and other
domain objects. They never take, store or call a gateway, repository, service, validator or clock. The service reads
what the decision needs through its ports and hands the data in; the domain objects decide. When the decision needs
data per element, the service reads it into a domain value and passes that in. *Prevents:* entanglement of the
domain with infrastructure, hidden I/O inside domain calls, domain tests that need mocks.
```java
// Avoid (in Orders) — the collection does I/O through a port
public OrderNumbers searchOverdue(PaymentGateway paymentGateway) {
   ...filter(order -> order.isOverdue(paymentGateway))...
}
// Prefer (in OrderService) — the service reads, the collection decides on data
var openOrders = orders.getOpen();
var payments = readPayments(openOrders);          // Payments: one domain value per OrderNumber
return openOrders.searchOverdue(payments);
```
