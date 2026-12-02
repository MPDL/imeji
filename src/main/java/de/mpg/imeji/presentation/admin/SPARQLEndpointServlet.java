package de.mpg.imeji.presentation.admin;

import java.io.IOException;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.LogManager;

import org.apache.jena.query.Query;
import org.apache.jena.query.QueryExecution;
import org.apache.jena.query.QueryExecutionFactory;
import org.apache.jena.query.QueryFactory;
import org.apache.jena.query.ReadWrite;
import org.apache.jena.query.ResultSet;
import org.apache.jena.query.ResultSetFormatter;
import org.apache.jena.query.Syntax;
import org.apache.jena.sparql.resultset.RDFOutput;
import org.apache.jena.sparql.resultset.ResultsFormat;
import org.apache.jena.tdb1.TDB1;

import de.mpg.imeji.logic.config.Imeji;
import de.mpg.imeji.logic.security.authorization.util.SecurityUtil;
import de.mpg.imeji.logic.util.StringHelper;
import de.mpg.imeji.presentation.session.SessionBean;

/**
 * Servlet implementing a sparql end point
 *
 * @author saquet
 *
 */
@WebServlet("/sparql")
public class SPARQLEndpointServlet extends HttpServlet {
  private static final Logger LOGGER = LogManager.getLogger(SPARQLEndpointServlet.class);
  private static final long serialVersionUID = 2718460776590689258L;

  @Override
  protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
    final String q = req.getParameter("q");
    final String format = req.getParameter("format");
    final String model = req.getParameter("model");
    final SessionBean session = (SessionBean) req.getSession(false).getAttribute(SessionBean.class.getSimpleName());
    if (!"".equals(q) && session.getUser() != null && SecurityUtil.authorization().isSysAdmin(session.getUser())) {
      try {
        Imeji.dataset.begin(ReadWrite.READ);
        final Query sparql = QueryFactory.create(q, Syntax.syntaxARQ);
        final QueryExecution exec = initQueryExecution(sparql, model);
        exec.getContext().set(TDB1.symUnionDefaultGraph, true);
        final ResultSet result = exec.execSelect();
        if ("table".equals(format)) {
          ResultSetFormatter.out(resp.getOutputStream(), result);
        } else if ("csv".equals(format) || "json".equals(format) || "tsv".equals(format)) {
          ResultSetFormatter.output(resp.getOutputStream(), result, getFormat(format));
        } else if ("ttl".equals(format)) {
          RDFOutput.outputAsRDF(resp.getOutputStream(), "TTL", result);
        } else {
          // Keep the historical default output (RDF/XML representation of the result set)
          RDFOutput.outputAsRDF(resp.getOutputStream(), "RDF/XML-ABBREV", result);
        }
      } catch (final Exception e) {
        LOGGER.error("spraql error: ", e);
        Imeji.dataset.abort();
      } finally {
        Imeji.dataset.commit();
        Imeji.dataset.end();
      }
    } else if (session.getUser() == null) {
      resp.sendError(HttpServletResponse.SC_FORBIDDEN, "imeji security: You need administration priviliges");
    } else if (SecurityUtil.authorization().isSysAdmin(session.getUser())) {
      resp.sendError(HttpServletResponse.SC_UNAUTHORIZED, "imeji security: You need to be signed-in");
    }
  }

  private QueryExecution initQueryExecution(Query sparql, String model) {
    final String modelName = getModelName(model);
    if (!StringHelper.isNullOrEmptyTrim(modelName)) {
      return QueryExecutionFactory.create(sparql, Imeji.dataset.getNamedModel(modelName));
    }
    return QueryExecutionFactory.create(sparql, Imeji.dataset);
  }

  private String getModelName(String name) {
    if ("item".equals(name)) {
      return Imeji.imageModel;
    } else if ("collection".equals(name)) {
      return Imeji.collectionModel;
    } else if ("statement".equals(name)) {
      return Imeji.statementModel;
    } else if ("facet".equals(name)) {
      return Imeji.facetModel;
    } else if ("user".equals(name)) {
      return Imeji.userModel;
    } else if ("content".equals(name)) {
      return Imeji.contentModel;
    }
    return name;
  }

  private ResultsFormat getFormat(String format) {
    if ("csv".equals(format)) {
      return ResultsFormat.CSV;
    } else if ("json".equals(format)) {
      return ResultsFormat.JSON;
    } else if ("tsv".equals(format)) {
      return ResultsFormat.TSV;
    }
    return ResultsFormat.XML;
  }
}
