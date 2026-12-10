package biblivre.core.schemas;

import java.util.Set;
import org.springframework.core.io.Resource;

public interface SchemaDAO {
    Set<SchemaDTO> list();

    /** Forgets the cached schema list so the next {@link #list()} reads global.schemas again. */
    void invalidateCache();

    boolean delete(SchemaDTO dto);

    boolean save(SchemaDTO dto);

    boolean exists(String schema);

    boolean createSchema(SchemaDTO dto, boolean addToGlobal, Resource databaseTemplate);
}
