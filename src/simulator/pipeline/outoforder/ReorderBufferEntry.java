package pipeline.outoforder;

import memorysystem.LSQEntry;
import generic.Core;
import generic.GlobalClock;
import generic.Instruction;

public class ReorderBufferEntry {
	
	private boolean isValid;
	private Instruction instruction;
	private int threadID;
	private int operand1PhyReg1;
	private int operand1PhyReg2;
	private int operand2PhyReg1;
	private int operand2PhyReg2;
	private boolean isOperand1Available;
	private boolean isOperand2Available;
	private boolean isOperand11Available;
	private boolean isOperand12Available;
	private boolean isOperand21Available;
	private boolean isOperand22Available;
	private int physicalDestinationRegister;
	private boolean isRenameDone;
	private boolean isIssued;
	private int FUInstance;								//which FU has been assigned
	private boolean isExecuted;
	private boolean isWriteBackDone1;
	private boolean isWriteBackDone2;
	private IWEntry associatedIWEntry;
	private LSQEntry lsqEntry = null;
	public boolean receivedValueThroughLSQForward;
	public int cacheLevelAtWhichLoadHit;
	public boolean hitConvertedDueToOracleExperiment;
	public boolean isCriticalByExpense;
	public boolean isLoadThatCausedROBStall;
	
	public long decodeTime;
	public long IWAddTime;
	public long issueTime;
	public long issueToL1Time;
	public long executionCompleteTime;
	public boolean isMispredictedBranch;
	public boolean isMispredictedPredicate;
	public long operandAvailableTime;
	public long commitTime;
	public long headPosition;
	public long tailPosition;
	
	public int CPbit =0;
	int pos;
	
	public boolean Tune2001_mark;
	public boolean visitedDuringRecursiveAnalysisForCriticalityTraining;
	
	
	OutOrderExecutionEngine execEngine;
	
	public ReorderBufferEntry(int pos, OutOrderExecutionEngine execEngine)
	{
		this.pos = pos;
		isValid = false;
		
		this.execEngine = execEngine;
		operandAvailableTime=-1;
		headPosition=-2;
		tailPosition=-2;
		
		issueToL1Time = -1;
		
		cacheLevelAtWhichLoadHit = -2;
		hitConvertedDueToOracleExperiment = false;
	}
	
			
	public Instruction getInstruction()
	{
		return instruction;
	}
	
	public void setInstruction(Instruction newInstruction)
	{
		instruction = newInstruction;
	}
	
	public boolean getIssued()
	{
		return isIssued;
	}
	
	public void setIssued(boolean issued)
	{
		if(isIssued == false && issued == true)
			issueTime = GlobalClock.getCurrentTime();
		
		isIssued = issued;		
	}

	public long getIssueToL1Time() {
		return issueToL1Time;
	}

	public void setIssueToL1Time(long issueToL1Time) {
		this.issueToL1Time = issueToL1Time;
	}

	public boolean getExecuted()
	{
		return isExecuted;
	}
	
	public void setExecuted(boolean executed)
	{
		if(isExecuted == false && executed == true)
		{
			executionCompleteTime = GlobalClock.getCurrentTime();
			
			if(getInstruction().isMispredictedBranch || getInstruction().isMispredictedPredicate)
			{
				if(getInstruction().getSerialNo() != execEngine.getFetcher().undetectedMispredictedInstructionSerialNo)
					misc.Error.showErrorAndExit("more than one mispredicted instruction in the pipeline simultaneously");
				execEngine.getFetcher().undetectedMispredictedInstructionSerialNo = -1;
			}
		}
		
		isExecuted = executed;
		
	}

	public long getHeadPosition() 
	{ 
		return headPosition; 
	}

	public void setHeadPosition(long headPosition) 
	{ 
		this.headPosition =  headPosition;
	}

	public long getTailPosition() 
	{ 
		return tailPosition; 
	}

	public void setTailPosition(long tailPosition) 
	{ 
		this.tailPosition =  tailPosition;
	}

	public long getOperandTime() 
	{
		return operandAvailableTime;
	}
	
	public void setOperandTime(long opTime)
	{
		this.operandAvailableTime = opTime;
	}
	public int getPhysicalDestinationRegister()
	{
		return physicalDestinationRegister;
	}
	
	public void setPhysicalDestinationRegister(int _physicalDestinationRegister)
	{
		physicalDestinationRegister = _physicalDestinationRegister;
	}
	
	public int getFUInstance()
	{
		return FUInstance;
	}
	
	public void setFUInstance(int _FUInstance)
	{
		FUInstance = _FUInstance;
	}
	
	public int getOperand1PhyReg1() {
		return operand1PhyReg1;
	}

	public void setOperand1PhyReg1(int operand1PhyReg1) {
		this.operand1PhyReg1 = operand1PhyReg1;
	}

	public int getOperand1PhyReg2() {
		return operand1PhyReg2;
	}

	public void setOperand1PhyReg2(int operand1PhyReg2) {
		this.operand1PhyReg2 = operand1PhyReg2;
	}

	public int getOperand2PhyReg1() {
		return operand2PhyReg1;
	}

	public void setOperand2PhyReg1(int operand2PhyReg1) {
		this.operand2PhyReg1 = operand2PhyReg1;
	}

	public int getOperand2PhyReg2() {
		return operand2PhyReg2;
	}

	public void setOperand2PhyReg2(int operand2PhyReg2) {
		this.operand2PhyReg2 = operand2PhyReg2;
	}

	public IWEntry getAssociatedIWEntry() {
		return associatedIWEntry;
	}

	public void setAssociatedIWEntry(IWEntry associatedIWEntry) {
		this.associatedIWEntry = associatedIWEntry;
	}
	
	public LSQEntry getLsqEntry() {
		return lsqEntry;
	}

	public void setLsqEntry(LSQEntry lsqEntry) {
		this.lsqEntry = lsqEntry;
	}

	public boolean isWriteBackDone1() {
		return isWriteBackDone1;
	}

	public void setWriteBackDone1(boolean isWriteBackDone1) {
		this.isWriteBackDone1 = isWriteBackDone1;
	}

	public boolean isWriteBackDone2() {
		return isWriteBackDone2;
	}

	public void setWriteBackDone2(boolean isWriteBackDone2) {
		this.isWriteBackDone2 = isWriteBackDone2;
	}
	
	public boolean isWriteBackDone()
	{
		return (isWriteBackDone1 && isWriteBackDone2);
	}
	public boolean isOperand1Available() {
		return isOperand1Available;
	}
	
	public void setOperand1Available(boolean isOperand1Available) {
		this.isOperand1Available = isOperand1Available;
		if(isOperand1Available==true && isOperand2Available()==true && this.operandAvailableTime==-1)
		{
			//this.setOperandTime(GlobalClock.getCurrentTime());
			operandAvailableTime = GlobalClock.getCurrentTime();
			}
	}
	
	public boolean isOperand2Available() {
		return isOperand2Available;
	}
	
	public void setOperand2Available(boolean isOperand2Available) {
		this.isOperand2Available = isOperand2Available;
		if(isOperand2Available()==true && isOperand1Available()==true && this.operandAvailableTime==-1)
		{
			this.setOperandTime(GlobalClock.getCurrentTime());
			operandAvailableTime = GlobalClock.getCurrentTime();
			}
		
	}
	
	public boolean isOperand11Available() {
		return isOperand11Available;
	}

	public void setOperand11Available(boolean isOperand11Available) {
		this.isOperand11Available = isOperand11Available;
		
	}

	public boolean isOperand12Available() {
		return isOperand12Available;
	}

	public void setOperand12Available(boolean isOperand12Available) {
		this.isOperand12Available = isOperand12Available;
		
	}

	public boolean isOperand21Available() {
		return isOperand21Available;
	}

	public void setOperand21Available(boolean isOperand21Available) {
		this.isOperand21Available = isOperand21Available;
		
	}

	public boolean isOperand22Available() {
		return isOperand22Available;
	}

	public void setOperand22Available(boolean isOperand22Available) {
		this.isOperand22Available = isOperand22Available;
		
	}
	
	public int getThreadID() {
		return threadID;
	}

	public void setThreadID(int threadID) {
		this.threadID = threadID;
	}

	public boolean isRenameDone() {
		return isRenameDone;
	}

	public void setRenameDone(boolean isRenameDone) {
		this.isRenameDone = isRenameDone;
	}

	public boolean isValid() {
		return isValid;
	}

	public void setValid(boolean isValid) {
		this.isValid = isValid;
	}
	public int getCPbit() {
		return CPbit;
	}

	public void setCPbit(int CPbit) {
		this.CPbit = CPbit;
	}
		
	public String toString()
	{
		StringBuilder sb = new StringBuilder();
		sb.append(instruction.toString());
		sb.append("thread ID = " + threadID + "\n");
		sb.append("phy regs = " + operand1PhyReg1 +  " " + operand1PhyReg2 + " ");
		sb.append(operand2PhyReg1 + " " + operand2PhyReg2 + " ");
		sb.append(physicalDestinationRegister + "\n");
		sb.append("op available = " + isOperand1Available + " " + isOperand2Available);
		sb.append(" " + isOperand11Available + " " + isOperand12Available + " ");
		sb.append(isOperand21Available + " " + isOperand22Available + "\n");
		sb.append("rename = " + isRenameDone);
		sb.append(" issued = " + isIssued + "\n");
		sb.append("fu = " + FUInstance + "\n");
		sb.append("exec = " + isExecuted + " ");
		sb.append("wb1 = " + isWriteBackDone1 + " ");
		sb.append("wb2 = " + isWriteBackDone2 + "\n");
		return sb.toString();
	}
	
	public void copy(ReorderBufferEntry source)
	{
		this.instruction.copy(source.getInstruction());
		this.threadID = source.threadID;
		this.operand1PhyReg1 = source.operand1PhyReg1;
		this.operand1PhyReg2 = source.operand1PhyReg2;
		this.operand2PhyReg1 = source.operand2PhyReg1;
		this.operand2PhyReg2 = source.operand2PhyReg2;
		this.physicalDestinationRegister = source.physicalDestinationRegister;
		this.FUInstance = source.FUInstance;			//which FU has been assigned
		this.decodeTime = source.decodeTime;
		this.IWAddTime = source.IWAddTime;
		this.issueTime = source.issueTime;
		this.issueToL1Time = source.issueToL1Time;
		this.executionCompleteTime = source.executionCompleteTime;
		this.isMispredictedBranch = source.isMispredictedBranch;
		this.isMispredictedPredicate = source.isMispredictedPredicate;
		this.receivedValueThroughLSQForward = source.receivedValueThroughLSQForward;
		this.cacheLevelAtWhichLoadHit = source.cacheLevelAtWhichLoadHit;
		this.hitConvertedDueToOracleExperiment = source.hitConvertedDueToOracleExperiment;
		this.operandAvailableTime = source.operandAvailableTime;
		this.commitTime = source.commitTime;
		this.headPosition = source.headPosition;
		this.tailPosition = source.tailPosition;
		this.CPbit = source.CPbit;
	}

}
