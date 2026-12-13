package ca.sentiercairn.contracts
import org.junit.platform.suite.api.*
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("contracts")
@ConfigurationParameter(key="cucumber.glue", value="ca.sentiercairn.contracts")
class ContractSuite
