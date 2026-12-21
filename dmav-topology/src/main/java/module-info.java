/** DMAV topology predicates for the public INTERLIS validation API. */
module guru.interlis.dmav.topology {
    requires transitive guru.interlis.validation;
    exports guru.interlis.dmav.topology;
    provides guru.interlis.validation.ValidationFunctionProvider
            with guru.interlis.dmav.topology.DmavTopologyFunctions;
}
