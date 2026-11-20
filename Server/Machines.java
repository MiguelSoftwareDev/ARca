
package A3SistemaDeFila.Server;
 
public class Machines {

    public static final String Machine1 = "Machine1";
    public static final String Machine2 = "Machine2";
    public static final String Machine3 = "Machine3";

    private final String id;

    protected Machines(String id) {
        if (id == null || !id.matches("[a-zA-Z0-9_-]{1,32}")) { 
            throw new IllegalArgumentException("ID de máquina inválido.");
        }  

        this.id = id;
    }

    public final String getId() {
        return id; 
    }
}
