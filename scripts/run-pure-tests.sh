#!/usr/bin/env bash
# Runs the money-rule tests (backend/src/test/.../MoneyRulesTest.java) with plain Java: no Maven, no Spring, no database.
# They use a tiny stand-in for JUnit, so the REAL test file runs unchanged. Needs a JDK (javac).
set -e
ROOT="$(cd "$(dirname "$0")/.." && pwd)"; J="$ROOT/backend/src/main/java/com/finova"; T="$ROOT/backend/src/test/java/com/finova"
S="$(mktemp -d)"; mkdir -p "$S/org/junit/jupiter/api" "$S/out"
cat > "$S/org/junit/jupiter/api/Test.java" <<'X'
package org.junit.jupiter.api;
import java.lang.annotation.*;
@Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD) public @interface Test {}
X
cat > "$S/org/junit/jupiter/api/Assertions.java" <<'X'
package org.junit.jupiter.api;
public class Assertions {
  public static void assertEquals(Object a, Object b){ if(!java.util.Objects.equals(a,b)) throw new AssertionError("expected <"+a+"> but was <"+b+">"); }
  public static void assertEquals(Object a, Object b, String m){ if(!java.util.Objects.equals(a,b)) throw new AssertionError(m+": expected <"+a+"> but was <"+b+">"); }
  public static void assertEquals(int a, int b){ if(a!=b) throw new AssertionError("expected <"+a+"> but was <"+b+">"); }
  public static void assertEquals(int a, int b, String m){ if(a!=b) throw new AssertionError(m+": expected <"+a+"> but was <"+b+">"); }
  public static void assertTrue(boolean c){ if(!c) throw new AssertionError("expected true"); }
  public static void assertFalse(boolean c){ if(c) throw new AssertionError("expected false"); }
  public interface Executable { void execute() throws Throwable; }
  public static <T extends Throwable> T assertThrows(Class<T> t, Executable e){ try { e.execute(); } catch (Throwable x) { if (t.isInstance(x)) return t.cast(x); throw new AssertionError("wrong exception: "+x); } throw new AssertionError("expected "+t.getSimpleName()); }
}
X
cat > "$S/Run.java" <<'X'
import java.lang.reflect.*;
public class Run { public static void main(String[] a) throws Exception { int ok=0,bad=0; Class<?> c=Class.forName(a[0]);
  for (Method m : c.getDeclaredMethods()) if (m.isAnnotationPresent(org.junit.jupiter.api.Test.class)) { m.setAccessible(true);
    Constructor<?> k=c.getDeclaredConstructor(); k.setAccessible(true);
    try { m.invoke(k.newInstance()); ok++; System.out.println("PASS "+m.getName()); } catch (InvocationTargetException e) { bad++; System.out.println("FAIL "+m.getName()+" -> "+e.getCause()); } }
  System.out.println("=== "+ok+" passed, "+bad+" failed"); System.exit(bad==0?0:1); } }
X
javac -d "$S/out" "$S"/org/junit/jupiter/api/*.java "$S/Run.java" \
  "$J/wallet/entity/WalletType.java" "$J/transaction/entity/TransactionType.java" "$J/transaction/entity/EntryType.java" \
  "$J"/transaction/domain/*.java "$T/transaction/MoneyRulesTest.java"
java -cp "$S/out" Run com.finova.transaction.MoneyRulesTest
