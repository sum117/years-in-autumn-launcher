import java.util.*;
import yia.PlainText;

public final class PlainTextTest {
    static Object result(boolean fast,String format,Object[] args) {
        try {
            return fast?PlainText.format(format,args):format.formatted(args);
        } catch (IllegalFormatException e) {
            return e.getClass();
        }
    }

    public static void main(String[] args) {
        int tests=0;
        for (var locale: List.of(Locale.US,Locale.forLanguageTag("pt-BR"),Locale.JAPAN)) {
            Locale.setDefault(locale);
            for (String format : List.of("","   ","Rosewood","São Paulo","橋の上","\tLine\n2","%%","%n",
                    "%","100%","%s","%1$s %2$d","%2$s","%3.1f","%d","%b","%1$tm","%q")) {
                for (Object[] values : new Object[][]{null,{}, {null}, {9}, {"label",2}, {75.5}, {false}}) {
                    if (!result(true,format,values).equals(result(false,format,values)))
                        throw new AssertionError(locale+" "+format);
                    tests++;
                }
            }
        }
        System.out.println("Translation format parity checks "+tests);
    }
}
