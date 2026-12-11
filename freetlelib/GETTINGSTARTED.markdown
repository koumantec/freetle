FREETLE XML TRANSFORMATION FRAMEWORK
====================================

# Copyright
Freetle is copyrighted by Lucas Bruand.

GETTING STARTED
---------------

# Pre-requisite

Freetle is written in Java and targets Java 25: you need a JDK 25 and Maven 3.9 or later.

# Choosing an IDE.

While it is possible to use no IDE, it is greatly advised to use one. Any Java IDE will do (Eclipse, IntelliJ IDEA...).

# Introduction to freetle concepts.
## XML Events.

Freetle uses a Stax pull parser to read sequences of events from XML Files.

## Streams

Freetle relies on lazy lists of XML events (`org.freetle.util.LazyList`, called streams below).
Streams are used as input and output of freetle transformations.
Streams are variations on Lists : They contain a finite, ordered suite of XML Events.
But they differ from Lists on their ability to be created on demand. They are said to be 'lazy'.
For example, when a XML file is parsed into a Stream of `XMLEvent`s, the XML file is _not_ loaded at once into memory :
The Stream summons `XMLEvent`s as needed, and the events already processed can be garbage collected.
Thus Streams are a very useful abstraction to limit memory usage while preserving the ability to write programs in an imperative manner.

## Context

During transformations, a Context is used to store information for later use.
A Context is any Java class, ideally an immutable record. It can be likened to a state of the parser.

## Context-Free Transformations

Freetle provides various types of transformations.
They come in two kinds :

 * Context-free transformations (which are derived from `ContextFreeTransform`).
 * Context-using or Context modifying transformations (which are derived from `ContextWritingTransform` or `ContextReadingTransform`).

Transformation can be combined using operators.

# Creating a project using a maven artifact.

	mvn archetype:generate -DarchetypeGroupId=org.freetle -DarchetypeArtifactId=freetle-archetype -DarchetypeVersion=1.0-SNAPSHOT
			       -DinteractiveMode=false -DgroupId=com.test -DartifactId=hello -Dpackage=com.test

# Proposed Structure of your transformations.

Freetle proposes a standard structure for transformations. This option is strongly encouraged but is not
the only option, Freetle does not impose it.

	Parser
	   ^
	   |
	Transformer

## Parser

A parser does not transform a stream, it merely matches the language grammar.
The Parser is often generated from an other grammar description such as XML Schema.

The parser comprehends a set of named methods (often called rules). The transforms and operators are inner
classes and methods of the model, so a parser extends the model (`CPSXMLModel` for XML):

```java
class TransformSampleParser extends CPSXMLModel<TransformSampleContext> {
    ChainedTransformRoot header()    { return start("catalog"); }
    ChainedTransformRoot footer()    { return end("catalog"); }
    ChainedTransformRoot element()   { return start("cd").then(end("cd")); }
    ChainedTransformRoot document()  { return header().then(element().oneOrMore()).then(footer()); }
    ChainedTransformRoot transform() { return document().metaProcess(new SpaceSkipingMetaProcessor()); }
}
```

Each rule has a name and a rule body which is a combination of operators and unit transformations.
Rules are used to decompose the grammar structure of the language to match.
For instance, the document rule indicate in its body that there is :

    1 A `header` rule.
    2 Any number of `element` and at least one.
    3 A `footer` rule.

A rule that refers to itself (directly or not) must not be built eagerly, or building it would never end.
Pass a `Supplier` to the operator, or use `ref`, so that it is built when first used:

```java
ChainedTransformRoot list() { return item().then(ref(this::list)).optional(); }
```

## Transformer

The Transformer inherits from the Parser class. It overrides specific rules in order to accomplish transformations in
the parsed stream. For example :

```java
class TransformSampleTransformer extends TransformSampleParser {
    /**
     * The element rule is overridden with a drop which suppresses all content
     * recognized in the element rule of the Parser
     */
    @Override
    ChainedTransformRoot element() { return super.element().andThen(drop); }
}
```

The element rule is overridden with a drop : It means that anything that the `super.element()` matched will be dropped.

## Why adopting the parser/transformation structuration.

The point of separating language matching from transforming proper is to ease upgrading the parser
when the language evolves. It is sometimes interesting to segment further the transformation into
multiple layers of transformation. One class of inheriting transformation mapping a different concern.

## Outputting text.

You can output text using the `push` method.

```java
@Override
ChainedTransformRoot element() { return super.element().andThen(drop.then(push("hello world\n"))); }
```

One can also output context-using text by using:

```java
push(context -> "hello %s".formatted(context.name()))
```

or XML content, with `pushNode` and the `Xml` builder:

```java
pushNode(context -> Xml.elem("cd", Xml.elem("title", Xml.text(context.title()))))
```

## Running a transformation.

`t.apply(success, failure)` turns the transformation into a `CFilter`, a function from a stream and a context to a stream:

```java
CFilter<XMLEvent, MyContext> filter = transform().apply(new CFilterIdentity(), new FailsCFilter());
LazyList<CPSTupleElement<XMLEvent>> result = filter.apply(XMLResultStreamUtils.loadXMLResultStream(input), context);
XMLResultStreamUtils.serializeXMLResultStream(result, writer);
```

To process documents larger than the memory, do not keep a reference to the input or result stream while it is
consumed: pass a `Supplier` to `serializeXMLResultStream`, as the archetype does.

# A more detailed view of the architecture.

## CPSStream

Freetle defines result streams as `XMLEvent` streams decorated with specific 'result' markers (Boolean):
a stream is a `LazyList<CPSTupleElement<E>>`, where

```java
public record CPSTupleElement<E>(E element, boolean isResult)
```

`CPSTupleElement` is the most basic type appearing in the freetle transformations.

`isResult` indicates whether the element is marked as a result or a tail. (`true` = result, `false` = tail)
A result without element (`element == null`) is an _empty positive_: a success that produced nothing.

Two properties of streams that are not enforced by the type system (But should always be verified) :

 * At a certain rank, every element is a tail.
 * Before this first tail element, all elements are results.

There can possibly be no result elements at all.

## Operators
In the freetle library, there are two types of operators:

### Binary operators
These are operators that take two operands, the left hand operand and the right hand operand.
They all accept either a transformation or a `Supplier` of transformation.

#### Sequence Operator.
Method : `then` (also `sequence(a, b, c...)`)

This is the most frequent (binary) operator. It call first the left hand operand, and then call the right hand operand
on what left from the first call (this is call the Tail).

Example of usage : `start("order").then(end("order"))`

Instance of matching XML : `<order></order>`

#### Compose Operator.
Method : `andThen` (`andThenContextFree` does not pass the context returned by the left hand operand)

Call the left hand operand and then call the right hand operand on the result returned from the first action.

#### Choice Operator
Method : `or` (also `choice(a, b, c...)`)

Call the left hand operand. If the result is positive, return it, else call the right hand operand.
NB : There is no backtracking coded so beware of factoring anything on the left.

Example of usage : `sequence(start("string"), takeText, end("string")).or(sequence(start("integer"), takeText, end("integer")))`

Instance of matching XML : `<integer>1224</integer>`

### Unary operators.
These are operators that take only one operand, named the underlying operand.
These are mainly constituted by cardinality operators. These operators are used to describe that the underlying
operand can be repeated.

#### Zero Or One Operator
Method : `optional()`

Example of usage : `start("order").then(end("order")).optional()`

Instance of matching XML : `<order/>`

#### Zero Or More Operator
Method : `zeroOrMore()`

Example of usage : `start("order").then(end("order")).zeroOrMore()`

Instance of matching XML : `<order/><order/>`

#### One Or More Operator
Method : `oneOrMore()`

Example of usage : `start("order").then(end("order")).oneOrMore()`

Instance of matching XML : `<order/><order/>`

### Element Matchers

#### Matching an opening tag
Method : `start`

Example of usage : `start("order")`

Instance of matching XML : `<order>`

#### Matching a closing tag
Method : `end`

Example of usage : `end("order")`

Instance of matching XML : `</order>`

# Migrating from Freetle 1.x (Scala)

Freetle 2 is a rewrite of the library in Java. The engine and its semantics are unchanged; the syntax follows Java:

| Freetle 1.x (Scala)                    | Freetle 2 (Java)                                   |
|----------------------------------------|----------------------------------------------------|
| `a ~ b`                                | `a.then(b)`                                        |
| `a \| b`                               | `a.or(b)`                                          |
| `a -> b`                               | `a.andThen(b)`                                     |
| `a !-> b`                              | `a.andThenContextFree(b)`                          |
| `a.*`, `a.+`, `a.?`                    | `a.zeroOrMore()`, `a.oneOrMore()`, `a.optional()`  |
| `<("x")`, `</("x")`                    | `start("x")`, `end("x")`                           |
| `>("text")`, `>(c => ...)`             | `push("text")`, `push(c -> ...)`                   |
| `new PushNode(c => <x>{...}</x>)`      | `pushNode(c -> Xml.elem("x", ...))`                |
| `const("abc")` (CPSTranslateModel)     | `literal("abc")`                                   |
| `with CPSMeta[C]`                      | nothing: `SpaceSkipingMetaProcessor` is in `CPSXMLModel` |
| `with FileSplitter[C]`                 | `extends FileSplitter<C>`                          |
| `CPSStream`                            | `LazyList<CPSTupleElement<E>>`                     |
| `(Some(e), true)`, `(None, true)`      | `CPSTupleElement.result(e)`, `CPSTupleElement.emptyPositive()` |
| `TransformBase.apply(stream, context)` | `TransformBase.transform(stream, context)`, returning a `CPSResult` |
| `partialapply`                         | `partialApply`                                     |
| `filter.currentContext.get`            | `filter.currentContext()`                          |

# Licensing
Freetle is licensed under the [Apache License 2.0](http://www.apache.org/licenses/LICENSE-2.0) (See attached).

# Disclaimer
Freetle is provided on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or
implied, including, without limitation, any warranties or conditions
of TITLE, NON-INFRINGEMENT, MERCHANTABILITY, or FITNESS FOR A
PARTICULAR PURPOSE. You are solely responsible for determining the
appropriateness of using or redistributing the Work and assume any
risks associated with Your exercise of permissions under this License.
