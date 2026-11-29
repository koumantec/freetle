 /*
  * Copyright 2010-2013 Lucas Bruand
  *
  * Licensed under the Apache License, Version 2.0 (the "License");
  * you may not use this file except in compliance with the License.
  * You may obtain a copy of the License at
  *
  *     http://www.apache.org/licenses/LICENSE-2.0
  *
  * Unless required by applicable law or agreed to in writing, software
  * distributed under the License is distributed on an "AS IS" BASIS,
  * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  * See the License for the specific language governing permissions and
  * limitations under the License.
  */
package org.freetle



/**
 * A CPSModel restricted to serializable elements.
 * (Its SortOperator used to be a verbatim copy of [[CPSModel.SortOperator]]: Scala 3 forbids
 * redefining an inner class in a subclass, so the inherited one is used.)
 */
class CPSModelSerializable[Element <: java.io.Serializable, Context] extends CPSModel[Element, Context]
