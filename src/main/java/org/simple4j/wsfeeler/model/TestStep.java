package org.simple4j.wsfeeler.model;

import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.InvocationTargetException;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * This class represents an abstract test step. Concrete implementation could be for a specific connector/protocol
 */
public abstract class TestStep implements ReportGenerator
{
	private static Logger logger = LoggerFactory.getLogger(TestStep.class);

	/**
	 * Name of the test step
	 */
	public String name = null;
	
	/**
	 * Short name of the test step. This will be the input properties filename without the suffix -input.properties
	 */
	public String shortName = null;
	
	/**
	 * File object of the input properties file
	 */
	public File testStepInputFile = null;
	
	/**
	 * Parent test case object
	 */
	public TestCase parent = null;
	
	/**
	 * Test suite object
	 */
	public TestSuite testSuite = null;
	
	/**
	 * Test step variables
	 */
	public Map<String, Object> testStepVariables = null;
	
	/**
	 * ExecutionResult of the TestStep.
	 */
	private ExecutionResult executionResult = null;
	
	//Start fields for reporting
	/**
	 * Reason text for fail or error execution
	 */
	private String failureErrorReason = null;

	//End fields for reporting
	
	/**
	 * Execution result of the step
	 * @return
	 */
	public ExecutionResult getExecutionResult()
	{
		return executionResult;
	}

	public void setExecutionResult(ExecutionResult executionResult)
	{
		this.executionResult = executionResult;
	}

	public TestStep(Map<String, Object> testStepInputVariables, File testStepInputFile, TestCase parent, TestSuite testSuite)
	{
		
		if(testStepInputFile.getName().matches("\\s"))
		{
			throw new RuntimeException("Test step name has space characters:"+testStepInputFile.getName());
		}
		if(testStepInputFile.getName().contains(";") || testStepInputFile.getName().contains(":"))
		{
			throw new RuntimeException("Test step name has colon and/or semicolon characters:"+testStepInputFile.getName());
		}

		this.testStepVariables=testStepInputVariables;
		this.testStepInputFile = testStepInputFile;
		this.testSuite = testSuite;
		String testStepAbsolutePath = testStepInputFile.getAbsolutePath();
		this.name = testStepAbsolutePath.substring(this.testSuite.getTestSuiteDirectory().getAbsolutePath().length(),testStepAbsolutePath.length()-"input.properties".length());

		// to make the regex in includesExcludes.properties to be platform independent, the paths in the testcase names are changed to forward slash
		if(this.name.contains("\\"))
			this.name = this.name.replace('\\', '/');

		String inputFileName = testStepInputFile.getName();
		logger.info("inputFileName {}", inputFileName);
		this.shortName = inputFileName.substring(0,inputFileName.length()-"-input.properties".length());
		logger.info("shortName {}", this.shortName);
		this.parent = parent;
	}

	/**
	 * Entry point method to execute the test step
	 * 
	 * @return ExecutionResult
	 */
	public ExecutionResult execute()
	{
		try
		{
			if(!this.testSuite.canExecuteTestStep(name))
			{
				logger.info("Skipping test step {} because of includesExcludes.properties", name);
				this.executionResult = ExecutionResult.SKIP;
				return this.executionResult;
			}
			
			boolean success = this.executeInternal();
			if(success)
				this.executionResult = ExecutionResult.PASS;
			else
				this.executionResult = ExecutionResult.FAIL;
			
			return this.executionResult;
		}
		catch(RuntimeException | Error e)
		{
			if(this.getFailureErrorReason() == null)
			{
				this.setFailureErrorReason("");
			}
			StringWriter sw = new StringWriter();
			e.printStackTrace(new PrintWriter(sw));
			String trace = sw.toString();
			
			String errorStr = this.getFailureErrorReason() + "\nError while executing step " + this.name + trace;
			this.setFailureErrorReason(errorStr);
			
			this.executionResult = ExecutionResult.ERROR;
			throw e;
		}
	}
	
	/**
	 * Abstract subclass entry point method to execute the test step
	 * 
	 * @return true if success
	 */
	protected abstract boolean executeInternal();
	
	/**
	 * Get test step property for cross reference
	 * 
	 * @param key
	 * @return
	 */
	public Object getProperty(String key)
	{
		logger.info("Entering getProperty {}", key);
		Object ret = this.testStepVariables.get(key);
		logger.info("Exiting getProperty {}", ret);
		return ret;
	}

	/**
	 * Factory method to get an instance of test step
	 */
	public static TestStep getInstance(String typeOfStep, Map<String, Object> testStepInputVariables, 
			File testStepInputFile, TestCase parent, TestSuite testSuite) throws InstantiationException, IllegalAccessException, IllegalArgumentException, InvocationTargetException, NoSuchMethodException, SecurityException, ClassNotFoundException
	{
		return (TestStep) Class.forName(typeOfStep).getConstructor(Map.class, File.class, TestCase.class, TestSuite.class)
				.newInstance(testStepInputVariables, testStepInputFile, parent, testSuite);
	}

	@Override
	public String toString()
	{
		StringBuilder builder = new StringBuilder();
		builder.append(super.toString()).append(" [name=").append(name).append(", shortName=").append(shortName)
				.append(", testStepInputFile=").append(testStepInputFile).append(", testStepVariables=")
				.append(testStepVariables).append(", executionResult=").append(executionResult).append("]");
		return builder.toString();
	}

	//Start methods for reporting

	/**
	 * Generates report and prints out in the logger.
	 * 
	 * @param level to identify the level of indentation while generating the report
	 * 
	 * @return - String used in the logger
	 */
	public String generateReport(int level)
	{
		StringBuilder retSB = this.testSuite.getIndentation(level);
		
		if( ExecutionResult.SKIP.equals(this.executionResult))
		{
			retSB.append("SKIPPED ");
		}
		if( ExecutionResult.PASS.equals(this.executionResult))
		{
			retSB.append("PASSED  ");
		}
		if( ExecutionResult.FAIL.equals(this.executionResult))
		{
			retSB.append("FAILED  ");
		}
		if( ExecutionResult.ERROR.equals(this.executionResult))
		{
			retSB.append("ERRORED  ");
		}
		retSB.append(this.shortName);
		String ret = retSB.toString();
		logger.info(ret);
		ret = "\n" + ret;
		return ret;
	}

	/**
	 * Returns the reason text for FAIL and ERROR cases
	 */
	public String getFailureErrorReason()
	{
		return failureErrorReason;
	}

	/**
	 * Sets the reason text for FAIL and ERROR cases
	 */
	public void setFailureErrorReason(String failureErrorReason)
	{
		this.failureErrorReason = failureErrorReason;
	}

	//End methods for reporting
}
