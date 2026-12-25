package biblivre.administration.reports.v2.persistence;

import biblivre.administration.reports.v2.exception.ReportException;
import biblivre.administration.reports.v2.model.JasperReportImpl;
import biblivre.administration.reports.v2.security.JrxmlTemplateValidator;
import biblivre.core.file.BiblivreFile;
import biblivre.core.file.MemoryFile;
import biblivre.digitalmedia.DigitalMediaDAO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.design.JasperDesign;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Stores report templates as their JRXML source in digital media.
 *
 * <p>Templates are compiled when they are used instead of being stored compiled: a compiled
 * template is a serialized Java object, and loading one deserializes whatever the store holds.
 * Keeping the source also lets every fill run the validator again.
 */
@Service
public class DigitalMediaJasperReportPersistence implements JasperReportPersistence {
    /** Name of the stored JRXML source. Templates stored compiled used {@code report.jrxml}. */
    static final String TEMPLATE_FILE_NAME = ReportMediaRegistry.TEMPLATE_FILE_NAME;

    private DigitalMediaDAO digitalMediaDAO;

    private JrxmlTemplateValidator validator;

    private ReportMediaRegistry reportMediaRegistry;

    @Override
    public JasperReportImpl compile(byte[] jrxml) throws ReportException {
        return compile(0, jrxml);
    }

    @Override
    public long save(byte[] jrxml) throws ReportException {
        reportMediaRegistry.requireReservedNames();

        try {
            return digitalMediaDAO.save(
                    new MemoryFile(
                            TEMPLATE_FILE_NAME,
                            "application/xml",
                            jrxml.length,
                            new ByteArrayInputStream(jrxml)));
        } catch (RuntimeException e) {
            throw new ReportException("Não foi possível salvar o modelo de relatório.", e);
        }
    }

    @Override
    public JasperReportImpl getById(long id) throws ReportException {
        byte[] jrxml;

        try (BiblivreFile file = digitalMediaDAO.load((int) id, TEMPLATE_FILE_NAME)) {
            if (file == null) {
                throw new ReportException(
                        "Este modelo foi enviado por uma versão anterior do Biblivre e precisa ser"
                                + " enviado novamente.");
            }

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            file.copy(outputStream);
            jrxml = outputStream.toByteArray();
        } catch (ReportException e) {
            throw e;
        } catch (Exception e) {
            throw new ReportException("Não foi possível carregar o modelo de relatório.", e);
        }

        return compile(id, jrxml);
    }

    private JasperReportImpl compile(long id, byte[] jrxml) throws ReportException {
        // Compiles the design the validator checked, not the bytes again.
        JasperDesign design = validator.validate(jrxml);

        try {
            JasperReport report = JasperCompileManager.compileReport(design);

            return new JasperReportImpl(id, report);
        } catch (JRException e) {
            throw new ReportException(
                    "Não foi possível compilar o modelo de relatório: " + e.getMessage(), e);
        }
    }

    @Autowired
    public void setDigitalMediaDAO(DigitalMediaDAO digitalMediaDAO) {
        this.digitalMediaDAO = digitalMediaDAO;
    }

    @Autowired
    public void setReportMediaRegistry(ReportMediaRegistry reportMediaRegistry) {
        this.reportMediaRegistry = reportMediaRegistry;
    }

    @Autowired
    public void setValidator(JrxmlTemplateValidator validator) {
        this.validator = validator;
    }
}
