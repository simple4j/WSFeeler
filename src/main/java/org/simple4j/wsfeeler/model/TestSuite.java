package org.simple4j.wsfeeler.model;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.UUID;

import org.simple4j.wsclient.exception.SystemException;
import org.simple4j.wsfeeler.core.ConfigLoader;
import org.simple4j.wsfeeler.core.TestCaseExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.context.support.ClassPathXmlApplicationContext;
import org.springframework.context.support.FileSystemXmlApplicationContext;

import bsh.EvalError;

/**
 * This class represents the test suite and entry point to trigger execution of test suite.
 * TestSuite consists of nested hierarchy of TestCases which can contain TestSteps.
 * Sibling test cases are executed in parallel and the test steps are executed in ascending sequence.
 * 
 * More details about the usage and structure of the test suite are documented in readme files and 
 * test step configuration files under src/test/resources
 */
public class TestSuite
{
	private static Logger logger = LoggerFactory.getLogger(TestSuite.class);
	
	private String testSuiteRoot = "/wstestsuite"; 
	private Map<String, Object> testSuiteVariables = null;
	private List<TestCase> testCases = null;
	private String includesTestCasesRegex = null;
	private String excludesTestCasesRegex = null;
	private String includesTestStepsRegex = null;
	private String excludesTestStepsRegex = null;
	private int testCaseExecutorThreadPoolSize = 5;
	private ApplicationContext connectorsApplicationContext = null;
	private File testSuiteDirectory = null;
	private boolean isClasspathTestSuiteRoot;
	private TestCaseExecutor testCaseExecutor = new TestCaseExecutor(null);
    private List<TestCase> failedTestCases = new ArrayList<TestCase>();
    private List<TestCase> erroredTestCases = new ArrayList<TestCase>();
    private List<TestCase> passedTestCases = new ArrayList<TestCase>();
    private List<TestCase> skippedTestCases = new ArrayList<TestCase>();
    private ApplicationContext testApplicationContext = null;

	public String getTestSuiteRoot()
	{
		return testSuiteRoot;
	}

	public void setTestSuiteRoot(String testSuiteRoot)
	{
		this.testSuiteRoot = testSuiteRoot;
	}

	public File getTestSuiteDirectory()
	{
		return testSuiteDirectory;
	}

	public void setTestSuiteDirectory(File testSuiteDirectory)
	{
		this.testSuiteDirectory = testSuiteDirectory;
	}

	public ApplicationContext getConnectorsApplicationContext()
	{
		return connectorsApplicationContext;
	}

	public void setConnectorsApplicationContext(ApplicationContext mainApplicationContext)
	{
		this.connectorsApplicationContext = mainApplicationContext;
	}

	public String getIncludesTestCasesRegex()
	{
		return includesTestCasesRegex;
	}

	public void setIncludesTestCasesRegex(String includesTestCasesRegex)
	{
		if(includesTestCasesRegex!= null && includesTestCasesRegex.trim().length()<=0)
			this.includesTestCasesRegex = null;
		this.includesTestCasesRegex = includesTestCasesRegex;
	}

	public String getExcludesTestCasesRegex()
	{
		return excludesTestCasesRegex;
	}

	public void setExcludesTestCasesRegex(String excludesTestCasesRegex)
	{
		if(excludesTestCasesRegex!= null && excludesTestCasesRegex.trim().length()<=0)
			this.excludesTestCasesRegex = null;
		this.excludesTestCasesRegex = excludesTestCasesRegex;
	}

	public String getIncludesTestStepsRegex()
	{
		return includesTestStepsRegex;
	}

	public void setIncludesTestStepsRegex(String includesTestStepsRegex)
	{
		if(includesTestStepsRegex!= null && includesTestStepsRegex.trim().length()<=0)
			this.includesTestStepsRegex = null;
		this.includesTestStepsRegex = includesTestStepsRegex;
	}

	public String getExcludesTestStepsRegex()
	{
		return excludesTestStepsRegex;
	}

	public void setExcludesTestStepsRegex(String excludesTestStepsRegex)
	{
		if(excludesTestStepsRegex!= null && excludesTestStepsRegex.trim().length()<=0)
			this.excludesTestStepsRegex = null;
		this.excludesTestStepsRegex = excludesTestStepsRegex;
	}

	public int getTestCaseExecutorThreadPoolSize()
	{
		return testCaseExecutorThreadPoolSize;
	}

	public void setTestCaseExecutorThreadPoolSize(int testCaseExecutorThreadPoolSize)
	{
		this.testCaseExecutorThreadPoolSize = testCaseExecutorThreadPoolSize;
	}

	public ApplicationContext getTestApplicationContext()
	{
		return testApplicationContext;
	}

	public void setTestApplicationContext(ApplicationContext testApplicationContext)
	{
		this.testApplicationContext = testApplicationContext;
	}

	private void initVariables()
	{
		try
		{
			if(this.testSuiteVariables == null)
			{
				testSuiteVariables = new HashMap<String, Object>();
				testSuiteVariables.put("TESTSUITE/HOSTNAME", InetAddress.getLocalHost().getHostName());
				testSuiteVariables.put("TESTSUITE/HOSTIP", InetAddress.getLocalHost().getHostAddress());
				testSuiteVariables.put("TESTSUITE/STARTTIME", ""+System.currentTimeMillis());
				testSuiteVariables.put("TESTSUITE/UUID", UUID.randomUUID().toString());
				testSuiteVariables.put("TESTSUITE/RAND5", ""+Math.round(Math.random()*99999));
				testSuiteVariables.put("TESTSUITE/RAND10", ""+Math.round(Math.random()*9999999999L));
			}
		} catch (UnknownHostException e)
		{
			throw new SystemException("", e);
		}
	}

	private void loadCustomVariables()
	{
        InputStream variablesStream = null;
        try
        {
            File testSuiteVariablesFile = new File(this.testSuiteDirectory,"/tsvariables.properties");
            if(testSuiteVariablesFile.exists())
            {
			variablesStream = new FileInputStream(testSuiteVariablesFile);
//            if(variablesStream == null)
//            {
//                logger.error("InputSteam is null when loading from classpath:/tsvariables.properties");
//                return;
//            }
			testSuiteVariables = ConfigLoader.loadVariables(variablesStream , testSuiteVariables, "TESTSUITE/");
			
//			File testSuiteVariables = ConfigLoader.getClassPathFile("/tsvariables.properties");
//			this.testSuiteDirectory = testSuiteVariables.getParentFile();
            }
        } catch (EvalError e)
		{
			throw new RuntimeException(e);
		} catch (IOException e)
		{
			throw new RuntimeException(e);
		}
    	finally
    	{
    		if(variablesStream != null)
    		{
				try
				{
					variablesStream.close();
				} catch (IOException e)
				{
					logger.warn("Error while closing custom variable stream for suite", e);
				}
    		}
    	}
        
	}

	private void loadConnectors()
	{
		if(isClasspathTestSuiteRoot)
		{
			connectorsApplicationContext = new ClassPathXmlApplicationContext(this.testSuiteRoot+"/connectors/main-appContext.xml");
		}
		else
		{
			connectorsApplicationContext = new FileSystemXmlApplicationContext("file:"+this.testSuiteDirectory.getAbsolutePath()+File.separator+"connectors"+File.separator+"main-appContext.xml");
		}
	}

	/**
	 * This is the entrypoint method to trigger execution of the test suite
	 * 
	 * @return - success boolean response
	 */
	public boolean execute()
	{
		try
		{
			startTimeMillisec = System.currentTimeMillis();
			this.initPath();
			this.initVariables();
			this.loadCustomVariables();
			logger.debug("Testcase variables after loading custom variables {}", this.testSuiteVariables);
			this.loadIncludesExcludes();
			this.loadConnectors();
			File testcasesDir = new File(this.testSuiteDirectory,"/testcases");
			this.testCases = testCaseExecutor.execute(testcasesDir, this);
			
		}
		finally
		{
			endTimeMillisec = System.currentTimeMillis();
		}
		this.generateReport();
		this.generateJUnitReport();
		if(this.failedTestCases.size() > 0)
		{
			return false;
		}
		return true;
	}
	
	private void generateJUnitReport()
	{
		StringBuilder reportXML = new StringBuilder();
		reportXML.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
		reportXML.append("<testsuite xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" xsi:noNamespaceSchemaLocation=\"https://maven.apache.org/surefire/maven-surefire-plugin/xsd/surefire-test-report-3.0.xsd\" version=\"3.0\" name=\"WSFeeler\"");
		reportXML.append(" time=\"").append((endTimeMillisec-startTimeMillisec)/1000);
		reportXML.append("\" tests=\"").append(this.passedTestCases.size() + this.skippedTestCases.size() + this.failedTestCases.size() + this.erroredTestCases.size());
		reportXML.append("\" errors=\"").append(this.erroredTestCases.size());
		reportXML.append("\" skipped=\"").append(this.skippedTestCases.size());
		reportXML.append("\" failures=\"").append(this.failedTestCases.size());
		reportXML.append("\">\n");
		appendProperties(reportXML);
    	generateTestCaseReportNodes(reportXML, this.passedTestCases);
    	generateTestCaseReportNodes(reportXML, this.skippedTestCases);
    	generateTestCaseReportNodes(reportXML, this.failedTestCases);
    	generateTestCaseReportNodes(reportXML, this.erroredTestCases);
		reportXML.append("</testsuite>\n");

		Path path = Path.of("./target/surefire-reports/TEST-WSFeeler.xml");
		try
		{
			Files.writeString(path, reportXML.toString(), StandardCharsets.UTF_8);
		} catch (IOException e)
		{
			throw new RuntimeException(e);
		}
	}

	private void appendProperties(StringBuilder reportXML)
	{
		StringBuilder indentation1 = this.getIndentation(1);
		StringBuilder indentation2 = this.getIndentation(2);
		reportXML.append(indentation1).append("<properties>\n");

		Map<String, String> systemProperties = this.getProperties();
		for (Map.Entry<String, String> entry : systemProperties.entrySet())
		{
			String key = entry.getKey();
			String val = entry.getValue();
			
			reportXML.append(indentation2).append("<property name=\"").append(key);
			reportXML.append("\" value=\"").append(val);
			reportXML.append("\"/>\n");
		}

		reportXML.append(indentation1).append("</properties>\n");
	}

    /** Merge env vars and system properties. System properties override env vars. */
    public Map<String, String> getProperties() {
        Map<String, String> result = new TreeMap<>();            // sorted keys, easier to read

        result.putAll(System.getenv());                          // 1. environment variables first

        Properties props = System.getProperties();
        for (String name : props.stringPropertyNames()) {        // 2. then properties on top (override)
            result.put(name, props.getProperty(name));
        }
        return result;
    }

	private void generateTestCaseReportNodes(StringBuilder reportXML, List<TestCase> testCases)
	{
		logger.info("Inside generateTestCaseReportNodes testCase.size() : {}", testCases.size());
		StringBuilder indentation1 = this.getIndentation(1);
		StringBuilder indentation2 = this.getIndentation(2);
		for(int i = 0 ; i < testCases.size() ; i++)
    	{
    		TestCase testCase = testCases.get(i);
			reportXML.append(indentation1).append("<testcase name=\"").append(testCase.getName());
    		reportXML.append("\" classname=\"WSFeeler\" time=\"").append(testCase.getExecutionTimeMillisec()/1000);
    		reportXML.append("\">\n");
    		
    		if(testCase.getExecutionResult().equals(ExecutionResult.SKIP))
    		{
        		reportXML.append(indentation2).append("<skipped message=\"SKIPPED\"/>\n");
    		}
    		
    		if(testCase.getExecutionResult().equals(ExecutionResult.FAIL))
    		{
        		reportXML.append(indentation2).append("<failure message=\"").append(escapeChars4Attribute(testCase.getFailureErrorReason()));
        		reportXML.append("\" type=\"ASSERTION_FAILURE\" />\n");
    		}
    		
    		if(testCase.getExecutionResult().equals(ExecutionResult.ERROR))
    		{
        		reportXML.append(indentation2).append("<error message=\"").append(escapeChars4Attribute(testCase.getErrorInstance().getMessage()));
        		reportXML.append("\" type=\"").append(testCase.getErrorInstance().getClass());
        		reportXML.append("\" />\n");
        		reportXML.append(indentation2).append("<system-err><![CDATA[").append(testCase.getFailureErrorReason()).append("]]></system-err>\n");
    		}
    		
    		
    		reportXML.append(indentation2).append("<system-out><![CDATA[").append(testCase.getExecutionOutput4Report());
    		reportXML.append("]]></system-out>\n");
    		reportXML.append(indentation1).append("</testcase>\n");
    	}
	}

	private Object escapeChars4Attribute(String string)
	{
		string = string.replaceAll("[&]", "&amp;");
		string = string.replaceAll("[']", "&apos;");
		string = string.replaceAll("[<]", "&lt;");
		string = string.replaceAll("[>]", "&gt;");
		return string.replaceAll("[\"]", "&quot;");
	}

	private long startTimeMillisec = 0;
	private long endTimeMillisec = 0;

	private void generateReport()
	{
		try
		{
			logger.info("\n~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~ WSFeeler test report start ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~\n");
			int level=0;
			for (Iterator<TestCase> iterator = testCases.iterator(); iterator.hasNext();)
			{
				TestCase testCase = iterator.next();
				testCase.generateReport(level);
			}
		}
		finally
		{
			logger.info("\n~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~  WSFeeler test report end  ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~\n");
			
		}
		
	}

	private void loadIncludesExcludes()
	{
		
		Properties includesExcludes = new Properties();
		InputStream is = null;
		String filename = "includesExcludes.properties";
		try
		{
			File file = new File(this.testSuiteDirectory, filename);
			if(file.exists() && file.isFile())
			{
				is = new FileInputStream(file);
				includesExcludes.load(is);
				this.setIncludesTestCasesRegex(includesExcludes.getProperty("includesTestCasesRegex"));
				this.setExcludesTestCasesRegex(includesExcludes.getProperty("excludesTestCasesRegex"));
				
				this.setIncludesTestStepsRegex(includesExcludes.getProperty("includesTestStepsRegex"));
				this.setExcludesTestStepsRegex(includesExcludes.getProperty("excludesTestStepsRegex"));
			}
		} catch (IOException e)
		{
			throw new RuntimeException("Exception whiel loading "+filename, e);
		}
		finally
		{
			if(is != null)
			{
				try
				{
					is.close();
				} catch (IOException e)
				{
					logger.warn("Exception while closing "+filename, e);
				}
			}
		}
		
	}

	private void initPath()
	{
		this.isClasspathTestSuiteRoot = true;
		this.testSuiteDirectory = getClassPathFile(this.testSuiteRoot);
		if(this.testSuiteDirectory == null || !this.testSuiteDirectory.exists())
		{
			this.testSuiteDirectory = new File(this.testSuiteRoot);
			this.isClasspathTestSuiteRoot = false;
		}
		
		if(!this.testSuiteDirectory.exists())
		{
			throw new RuntimeException("Testsuite directory does not exist:"+this.testSuiteDirectory);
		}

		if(!this.testSuiteDirectory.isDirectory())
		{
			throw new RuntimeException("Testsuite root is not a directory:"+this.testSuiteDirectory);
		}
	}

	private File getClassPathFile(String path)
	{
		URL resource = ConfigLoader.class.getResource(path);
		if (resource == null || resource.getFile() == null)
			return null;
		return new File(resource.getFile());
	}

	public boolean canExecuteTestCase(String testCaseName)
	{
		return this.canExecute(testCaseName, this.includesTestCasesRegex, this.excludesTestCasesRegex);
	}
	
	public boolean canExecuteTestStep(String testStepName)
	{
		return this.canExecute(testStepName, this.includesTestStepsRegex, this.excludesTestStepsRegex);
	}
	
	private boolean canExecute(String testCaseName, String includesRegex, String excludesRegex)
	{
		boolean ret = true;
		
		if(testCaseName == null)
			return false;
		
		if(includesRegex == null || testCaseName.matches(includesRegex))
			ret = true;
		
		if(excludesRegex != null && testCaseName.matches(excludesRegex))
			ret = false;
		
		return ret;
	}
	
	public Object getTestSuiteVariableValue(String variableName)
	{
		if(this.testSuiteVariables == null)
			return null;
		
		logger.debug("getTestSuiteVariableValue {}", variableName);
		
		return this.testSuiteVariables.get(variableName);
	}

	public Map<String, Object> getTestSuiteVariables()
	{
		return testSuiteVariables;
	}

	public void setTestSuiteVariables(Map<String, Object> testSuiteVariables)
	{
		this.testSuiteVariables = testSuiteVariables;
	}

	public void addFailedTestCases(TestCase testCase)
	{
		failedTestCases.add(testCase);
		
	}

	public List<TestCase> getFailedTestCases()
	{
		return failedTestCases;
	}

	public void addErroredTestCases(TestCase testCase)
	{
		erroredTestCases.add(testCase);
		
	}

	public List<TestCase> getErroredTestCases()
	{
		return erroredTestCases;
	}

	public void addPassedTestCases(TestCase testCase)
	{
		passedTestCases.add(testCase);
	}

	public List<TestCase> getPassedTestCases()
	{
		return passedTestCases;
	}

	public void addSkippedTestCases(TestCase testCase)
	{
		skippedTestCases.add(testCase);
	}

	public List<TestCase> getSkippedTestCases()
	{
		return skippedTestCases;
	}

	public List<TestCase> getTestCases()
	{
		return testCases;
	}

	public StringBuilder getIndentation(int level)
	{
		StringBuilder indentation = new StringBuilder();
		for(int i = 0 ; i < level; i++)
			indentation.append("   ");
		
		return indentation;
	}
	
	
}
