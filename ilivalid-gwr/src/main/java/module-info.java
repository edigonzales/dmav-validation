/** Offline GWR predicates and an optional local SQLite source. */
module guru.interlis.gwr {
    requires transitive guru.interlis.validation;
    requires org.xerial.sqlitejdbc;
    requires java.sql;
    requires guru.interlis.validation.host;
    exports guru.interlis.gwr;
    provides guru.interlis.validation.ValidationFunctionProvider with guru.interlis.gwr.GwrFunctions;
}
