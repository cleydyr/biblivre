package biblivre.update;

import biblivre.core.Updates;
import biblivre.core.schemas.SchemaDAO;
import biblivre.core.schemas.SchemaDTO;
import biblivre.core.utils.Constants;
import biblivre.login.InitialAdminPassword;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class UpdateInializingBean implements InitializingBean {
    private Updates updatesSuite;

    private SchemaDAO schemaDAO;

    private InitialAdminPassword initialAdminPassword;

    @Override
    public void afterPropertiesSet() {
        updatesSuite.globalUpdate();
        initialAdminPassword.tryReplaceShippedPasswords(Constants.GLOBAL_SCHEMA);

        for (SchemaDTO schema : schemaDAO.list()) {
            updatesSuite.schemaUpdate(schema.getSchema());
            initialAdminPassword.tryReplaceShippedPasswords(schema.getSchema());
        }
    }

    @Autowired
    public void setUpdates(Updates updateSuite) {
        this.updatesSuite = updateSuite;
    }

    @Autowired
    public void setInitialAdminPassword(InitialAdminPassword initialAdminPassword) {
        this.initialAdminPassword = initialAdminPassword;
    }

    @Autowired
    public void setSchemaDAO(SchemaDAO schemaDAO) {
        this.schemaDAO = schemaDAO;
    }
}
