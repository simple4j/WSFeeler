package org.simple4j.wsfeeler.model;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;

import org.simple4j.wsfeeler.core.ConfigLoader;
import org.simple4j.wsfeeler.core.TestCaseExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import bsh.EvalError;

/**
 * This class represents a test case in the test suite
 */
public class TestCase implements Callable<ExecutionResult>, ReportGenerator
{
	private static Logger logger = LoggerFactory.getLogger(TestCase.class);
	
	/**
	 * Name of the test case
	 */
	private String name = null;
	
	/**
	 * shortName is the directory name of the test case directory
	 */
	private String shortName = null;
	
	/**
	 * Directory of the test case
	 */
	private File testCaseDirectory = null;
	
	/**
	 * Parent test case object
	 */
	private TestCase parent = null;
	
	/**
	 * Test suite object
	 */
	private TestSuite testSuite = null;
	
	/**
	 * Test case variables for cross reference
	 */
	private Map<String, Object> testCaseVariables = null;
	
	/**
	 * Map of test step name and test step object
	 */
	private Map<String, TestStep> executedTestSteps = new HashMap<String, TestStep>();
	
	/**
	 * Test case executor to execute child test cases
	 */
	private TestCaseExecutor testCaseExecutor = new TestCaseExecutor(this);
	
	/**
	 * ExecutionResult of this TestCase. It can be derived based on sub-TestCase and TestSteps
	 */
	private ExecutionResult executionResult = ExecutionResult.PASS;
	
	private Map<String, TestCase> executedSubTestCases = new HashMap<String, TestCase>();
	
	/**
	 * Collection of children TestStep and TestCases for report generation
	 */
	private List<ReportGenerator> testStepTestCases = null;
	
	//Start fields for reporting
	/**
	 * Standard output from test case execution for reporting 
	 */
	private String executionOutput4Report = null;

	/**
	 * Execution start time
	 */
	private long startTimeMillisec = 0;
	
	/**
	 * Execution end time
	 */
	private long endTimeMillisec = 0;
	
	/**
	 * Throwable instance if the execution throw one resulting in error
	 */
	private Throwable errorInstance = null;
	//End fields for reporting
	
	public String getName()
	{
		return name;
	}

	public ExecutionResult getExecutionResult()
	{
		return executionResult;
	}

	public void setExecutionResult(ExecutionResult executionResult)
	{
		logger.info("Inside setExecutionResult: {}", executionResult);
		if(this.executionResult != null)
		{
			if(this.executionResult.equals(ExecutionResult.ERROR))
				return;
			if(this.executionResult.equals(ExecutionResult.FAIL) && !executionResult.equals(ExecutionResult.ERROR))
				return;
		}
		this.executionResult = executionResult;
	}

	public TestCase(File testCaseDirectory, TestSuite testSuite, TestCase parent)
	{
		if(testCaseDirectory.getName().matches("\\s"))
		{
			throw new RuntimeException("Test case directory name has space characters:"+testCaseDirectory.getName());
		}
		if(testCaseDirectory.getName().contains(";") || testCaseDirectory.getName().contains(":"))
		{
			throw new RuntimeException("Test case directory name has colon and/or semicolon characters:"+testCaseDirectory.getName());
		}
		this.testSuite = testSuite;
		this.name = testCaseDirectory.getAbsolutePath().substring(this.testSuite.getTestSuiteDirectory().getAbsolutePath().length());
		
		// to make the regex in includesExcludes.properties to be platform independent, the paths in the testcase names are changed to forward slash
		if(this.name.contains("\\"))
			this.name = this.name.replace('\\', '/');
		this.shortName = testCaseDirectory.getName();
		this.testCaseDirectory = testCaseDirectory;
		this.parent = parent;
	}

	/**
	 * Entry point method to execute the test case
	 * 
	 * @return
	 * @throws IOException
	 * @throws InstantiationException
	 * @throws IllegalAccessException
	 * @throws IllegalArgumentException
	 * @throws InvocationTargetException
	 * @throws NoSuchMethodException
	 * @throws SecurityException
	 * @throws ClassNotFoundException
	 * @throws InterruptedException
	 * @throws ExecutionException
	 */
	public void execute() throws IOException, InstantiationException, IllegalAccessException, IllegalArgumentException, InvocationTargetException, NoSuchMethodException, SecurityException, ClassNotFoundException, InterruptedException, ExecutionException
	{
		try
		{
			this.startTimeMillisec = System.currentTimeMillis();
			logger.info("Inside execute:{}", name);
			if(!this.testSuite.canExecuteTestCase(name))
			{
				logger.info("SKIPPING: Testcase {} because of includesExcludes.properties", this.name);
				this.setExecutionResult(ExecutionResult.SKIP);
				return;
			}
			initVariables();
			loadCustomVariables();
			File[] children = this.testCaseDirectory.listFiles();
			if(children == null || children.length == 0 )
			{
				logger.info("SKIPPING: Testcase {} because of no sub-TestCase or TestSteps", this.name);
				this.setExecutionResult(ExecutionResult.SKIP);
				return;
			}
			List<File> sortedChildren = this.sortFiles(children);
			List<File> sortedTestCaseDirectories = new ArrayList<File>();
			boolean hasTestStepsOrTestCases = false;
			for (int i=0 ; i < sortedChildren.size() ; i++)
			{
				File child = sortedChildren.get(i);
				if(child.getName().endsWith("input.properties"))
				{
					if(sortedTestCaseDirectories.size() > 0)
					{
						executeTestCases(sortedTestCaseDirectories);
						if(ExecutionResult.ERROR.equals(this.executionResult) || ExecutionResult.FAIL.equals(this.executionResult))
							return;
	
						sortedTestCaseDirectories.clear();
					}
					hasTestStepsOrTestCases = true;
		            executeTestStep(child);
		            if(ExecutionResult.FAIL.equals(this.executionResult)
		            		|| ExecutionResult.ERROR.equals(this.executionResult))
		            {
		                return;
		            }
	
				}
				else if(child.isDirectory() && child.exists())
				{
					hasTestStepsOrTestCases = true;
					sortedTestCaseDirectories.add(child);
				}
			}
			
			if(sortedTestCaseDirectories.size() > 0)
			{
				executeTestCases(sortedTestCaseDirectories);
	
			}
	
			if(hasTestStepsOrTestCases)
			{
				this.setExecutionResult(ExecutionResult.PASS);
			}
			else
			{
				logger.info("SKIPPING: Testcase {} because of no sub-TestCase or TestSteps", this.name);
				this.setExecutionResult(ExecutionResult.SKIP);
			}
		}
		catch(Throwable t)
		{
			this.setExecutionResult(ExecutionResult.ERROR);
			logger.error("Error while executing test case {}",  this, t);
			this.errorInstance = t;
		}
		finally
		{
			if(executionResult.equals(executionResult.PASS))
				this.testSuite.addPassedTestCases(this);
			
			if(executionResult.equals(executionResult.SKIP))
				this.testSuite.addSkippedTestCases(this);
			
			if(executionResult.equals(executionResult.FAIL))
				this.testSuite.addFailedTestCases(this);
			
			if(executionResult.equals(executionResult.ERROR))
				this.testSuite.addErroredTestCases(this);

			this.endTimeMillisec = System.currentTimeMillis();
		}
	}

	private void executeTestCases(List<File> sortedTestCaseDirectories)
	{
		List<TestCase> subTestCases = this.testCaseExecutor.execute(sortedTestCaseDirectories, testSuite);
		if(this.testStepTestCases == null)
			this.testStepTestCases = new LinkedList<ReportGenerator>();
		this.testStepTestCases.addAll(subTestCases);
		for(int j = 0 ; j < subTestCases.size() ; j++)
		{
			TestCase subTestCase = subTestCases.get(j);
			this.executedSubTestCases.put(subTestCase.shortName, subTestCase);
			if(ExecutionResult.ERROR.equals(subTestCase.executionResult))
			{
				this.setExecutionResult(ExecutionResult.ERROR);
				
				//below assignment could over write if multiple sub test cases result in ERROR.
				// the errorType can be changed to an array or collection as the limitation is from JUnit surefire plugin report xml
				this.errorInstance = subTestCase.errorInstance;
			}
			if(ExecutionResult.FAIL.equals(subTestCase.executionResult))
			{
				this.setExecutionResult(ExecutionResult.FAIL);
			}
			
		}
	}

    private void executeTestStep(File testStepFile) throws FileNotFoundException, IOException, InstantiationException, IllegalAccessException, IllegalArgumentException, InvocationTargetException, NoSuchMethodException, SecurityException, ClassNotFoundException
	{
    	try
    	{
    		logger.info("~~~~~~~~~~~~~~~~~~~ Start execution of step:{}", testStepFile);
			Map<String, Object> testStepInputVariables = ConfigLoader.loadVariables(testStepFile, this);
			logger.info("Teststep input variables:{}", testStepInputVariables);
	        String typeOfStep = (String) testStepInputVariables.get("TypeOfStep");
	        if(typeOfStep == null || typeOfStep.trim().length() == 0)
	        {
	            String errorMessage = "TypeOfStep missing in file:"+testStepFile;
				logger.error(errorMessage);
				this.setExecutionResult(ExecutionResult.ERROR);
				RuntimeException runtimeException = new RuntimeException(errorMessage);
				this.errorInstance = runtimeException;
	    		throw runtimeException;
	        }
	        else
	        {
				TestStep step = TestStep.getInstance(typeOfStep, testStepInputVariables, testStepFile, this, this.testSuite);
				this.executedTestSteps.put(step.shortName, step);
				try
				{
					ExecutionResult ret = step.execute();
	        		if(ExecutionResult.FAIL.equals(ret))
	        		{
	        			this.setExecutionResult(ExecutionResult.FAIL);
	        		}
				}
				catch (Throwable t)
				{
					this.setExecutionResult(ExecutionResult.ERROR);
					logger.error("Error while executing step {}",  step, t);
					this.errorInstance = t;
					throw t;
				}
	        	finally
	        	{
					if(this.testStepTestCases == null)
						this.testStepTestCases = new LinkedList<ReportGenerator>();
					this.testStepTestCases.add(step);
	        	}
				return;
	        }
    	}
    	finally
    	{
    		logger.info("~~~~~~~~~~~~~~~~~~~ End execution of step:{}", testStepFile);
    	}
	}

	private List<File> sortFiles(File[] testcaseDirs) {
        List<File> testcaseDirsList = null;
        if(testcaseDirs != null)
        {
            testcaseDirsList = Arrays.asList(testcaseDirs);
            Comparator<? super File> c = new Comparator<File>() {

                public int compare(File o1, File o2) {
                    return o1.getName().compareTo(o2.getName());
                }
            };
            Collections.sort(testcaseDirsList, c );

        }
        return testcaseDirsList;
    }

	private void initVariables()
	{
		if(this.testCaseVariables == null)
		{
			this.testCaseVariables = new ConcurrentHashMap<String, Object>();
			Map<String, Object> testSuiteVariables = this.testSuite.getTestSuiteVariables();
            for (Entry<String, Object> entry : testSuiteVariables.entrySet())
			{
				this.testCaseVariables.put(entry.getKey(), entry.getValue());
			}
			testCaseVariables.put("TESTCASE/STARTTIME", ""+System.currentTimeMillis());
			testCaseVariables.put("TESTCASE/UUID", UUID.randomUUID().toString());
			testCaseVariables.put("TESTCASE/RAND5", ""+Math.round(Math.random()*99999));
			testCaseVariables.put("TESTCASE/RAND10", ""+Math.round(Math.random()*9999999999L));
		}
	}

	private void loadCustomVariables()
	{
        InputStream variablesStream = null;
        try
        {
            File tcVariablesFile = new File(this.testCaseDirectory,"tcvariables.properties");
            if(tcVariablesFile.exists())
            {
    			variablesStream = new FileInputStream(tcVariablesFile);
    			testCaseVariables = ConfigLoader.loadVariables(variablesStream , testCaseVariables, "TESTCASE/");
            }
        } catch (EvalError e)
		{
			throw new RuntimeException(e);
		} catch (FileNotFoundException e)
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
					logger.warn("Error while closing cutom variable stream for case:{}", this.name, e);
				}
    		}
    	}
	}

	@Override
	public ExecutionResult call() throws Exception
	{
		
        this.execute();
        
        if(ExecutionResult.ERROR.equals(this.executionResult))
        {
            logger.info("ERROR: Testcase {}",this.name);
        }
        if(ExecutionResult.FAIL.equals(this.executionResult))
        {
            logger.info("FAILURE: Testcase {}",this.name);
        }

        return this.executionResult;
	}

	/**
	 * Get test case property for cross reference
	 * 
	 * @param key
	 * @return
	 */
	public Object getProperty(String key)
	{
		logger.info("Entering getProperty {} {}", this.testCaseDirectory, key);
		if(key.startsWith("../"))
		{
			logger.info("Starts with ../");
			if(this.parent != null)
			{
				return this.parent.getProperty(key.substring(3));
			}
			else
			{
				throw new RuntimeException("Looking up parent property:"+key+", missing parent test case.");
			}
		}
		else
		{
			if(key.startsWith("TESTSUITE/"))
			{
				logger.info("Starts with TESTSUITE/");
				return this.testSuite.getTestSuiteVariableValue(key);
			}
			else
			{
				if(key.startsWith("./"))
				{
					logger.info("Starts with ./");
					key = key.substring(2);
				}

				if(key.startsWith("TESTCASE/"))
				{
					logger.info("Starts with TESTCASE/");
					return this.testCaseVariables.get(key);
				}
				if(key.indexOf("/") > 1)
				{
					logger.info("Contains /");
					String stepOrCaseName = key.substring(0,key.indexOf("/"));
					logger.info("stepName {}", stepOrCaseName);
					if(stepOrCaseName == null || stepOrCaseName.trim().length() < 1)
						return null;
					key = key.substring(key.indexOf("/")+1);
					logger.info("key {}", key);
					if(key == null || key.trim().length() < 1)
						return null;
					TestStep testStep = this.executedTestSteps.get(stepOrCaseName);
					logger.info("testStep {}", testStep);
					if(testStep == null)
					{
						if(this.executedSubTestCases.get(stepOrCaseName) == null)
							return null;
						else
						{
							return this.executedSubTestCases.get(stepOrCaseName).getProperty(key);
						}
					}
					return testStep.getProperty(key);
				}
				return this.testCaseVariables.get(key);
			}
		}
	}

	@Override
	public String toString()
	{
		StringBuilder builder = new StringBuilder();
		builder.append(super.toString()).append(" [name=").append(name).append(", testCaseDirectory=").append(testCaseDirectory)
				.append(", testCaseVariables=").append(testCaseVariables).append(", executedSubTestCases=").append(executedSubTestCases).append(", executedTestSteps=").append(executedTestSteps)
				.append(", executionResult=").append(executionResult).append(", testStepTestCases=").append(testStepTestCases).append("]");
		return builder.toString();
	}

	//Start methods for reporting

	/**
	 * Standard output text from the execution.
	 * This does not catch all the standard output logged by the execution via System.out or logging frameworks.
	 * This only returns what is added as standard output for reporting.
	 * 
	 * @return
	 */
	public String getExecutionOutput4Report()
	{
		return executionOutput4Report;
	}

	/**
	 * Returns the Throwable instance thats thrown if the execution results in ERROR
	 * 
	 * @return
	 */
	public Throwable getErrorInstance()
	{
		return errorInstance;
	}

	/**
	 * Generates report and prints out in the logger
	 * @param level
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
		
		retSB.append(this.name);
		logger.info(retSB.toString());

		if(testStepTestCases != null)
		{
			for (Iterator<ReportGenerator> iterator = testStepTestCases.iterator(); iterator.hasNext();)
			{
				ReportGenerator testStepTestCase = iterator.next();
				retSB.append(testStepTestCase.generateReport(level+1));
			}
		}
		retSB.insert(0, '\n');
		this.executionOutput4Report = retSB.toString(); 
		return this.executionOutput4Report;
	}
	
	/**
	 * Returns the reason text for FAIL and ERROR cases
	 */
	public String getFailureErrorReason()
	{
		StringBuilder retSB = new StringBuilder();
		
		if(testStepTestCases != null)
		{
			for (Iterator<ReportGenerator> iterator = testStepTestCases.iterator(); iterator.hasNext();)
			{
				ReportGenerator testStepTestCase = iterator.next();
				if(testStepTestCase.getFailureErrorReason() != null)
					retSB.append(testStepTestCase.getFailureErrorReason());
			}
		}
		return retSB.toString();
	}

	/**
	 * Returns the amount of time the execution of the test case took in milliseconds.
	 * Before the execution, this method will return 0
	 * @return
	 */
	public long getExecutionTimeMillisec()
	{
		return this.endTimeMillisec - this.startTimeMillisec;
	}
	
	//End methods for reporting
}
