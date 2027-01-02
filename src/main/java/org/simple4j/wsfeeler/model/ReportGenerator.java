package org.simple4j.wsfeeler.model;

public interface ReportGenerator
{

	/**
	 * Generates report and prints out in the logger
	 * @param level
	 * @return  - String used in the logger
	 */
	public String generateReport(int level);
	
	/**
	 * Return the reason text for failure or error
	 * 
	 * @return
	 */
	public String getFailureErrorReason();
}
