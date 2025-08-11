package pipeline.outoforder;

import generic.Core;
import generic.Event;
import generic.EventQueue;
import generic.GlobalClock;
import generic.Instruction;
import generic.OperandType;
import generic.OperationType;
import generic.PinPointsProcessing;
import generic.PortType;
import generic.RequestType;
import generic.SimulationElement;
import generic.Statistics;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.util.HashMap;
import java.util.zip.GZIPOutputStream;

import main.ArchitecturalComponent;
import main.CustomObjectPool;
import pipeline.branchpredictor.TAGESCL.TAGESCL;
import config.EmulatorConfig;
import config.EnergyConfig;
import config.SimulationConfig;
import pipeline.criticality_subsystem.PredictorTable;
import pipeline.criticality_subsystem.GraphModel;
import config.BranchPredictorConfig.BP;
import pipeline.outoforder.RenameLogic;

import java.lang.Float;
public class ReorderBuffer extends SimulationElement{
	
	private Core core;	
	OutOrderExecutionEngine execEngine;
	int retireWidth;
	
	ReorderBufferEntry[] ROB;
	int MaxROBSize;	
	int head;
	int tail;
	
	int numCPUIDsInBuffer;
	int numMFencesInBuffer;
	int numSFencesInBuffer;
	int numLFencesInBuffer;
	
	int stall1Count;
	int stall2Count;
	int stall3Count;
	int stall4Count;
	int stall5Count;
	int stall6Count;
	public long branchCount;
	public long mispredCount;
	public long predicateCount;
	public long predicateMispredCount;
	long jumpCount;
	long targetMispredCount;
	long lastValidIPSeen;
	
	long headIndexAtExecutionTime =0;
	long tailIndexAtExecutionTime =0;
	float penalty =0;
	long br_penalty=0;
	long diff =0;
	long CurrentBranchIndex=0;
	long numAccesses;
	
	public BufferedWriter bw;
	public FileWriter fw;
	
	public long numInstructionsCommittedInLastEpoch;
	public long timeOfLastEpochCounterReset;
	
	public ReorderBuffer(Core _core, OutOrderExecutionEngine execEngine)
	{
		super(PortType.Unlimited, -1, -1, -1, -1);
		
		core = _core;
		this.execEngine = execEngine;
		retireWidth = core.getRetireWidth();
		
		MaxROBSize = core.getReorderBufferSize();
		head = -1;
		tail = -1;
		ROB = new ReorderBufferEntry[MaxROBSize];		
		for(int i = 0; i < MaxROBSize; i++)
		{
			ROB[i] = new ReorderBufferEntry(i, execEngine);
		}
		
		numCPUIDsInBuffer = 0;
		numMFencesInBuffer = 0;
		numSFencesInBuffer = 0;
		numLFencesInBuffer = 0;
		
		stall1Count = 0;
		stall2Count = 0;
		stall3Count = 0;
		stall4Count = 0;
		stall5Count = 0;
		stall6Count = 0;
		mispredCount = 0;
		branchCount = 0;
		lastValidIPSeen = -1;
		
		if(EmulatorConfig.storeExecutionTraceInAFile == true)
		{
	        try
			{
	        	File f = new File(EmulatorConfig.basenameForTraceFiles + "_" + core.getCore_number() + ".gz");
				if(f.exists() && !f.isDirectory())
				{
					misc.Error.showErrorAndExit("Trace file already present : " + EmulatorConfig.basenameForTraceFiles + " !!" + 
							"\nKindly rename the trace file and start collecting trace again.");
				}
				bw = new BufferedWriter(new OutputStreamWriter(new GZIPOutputStream(new FileOutputStream(EmulatorConfig.basenameForTraceFiles + "_" + core.getCore_number() + ".gz"))));
			}
			catch (IOException e) {
	            e.printStackTrace();
            	misc.Error.showErrorAndExit(e.getMessage());
	        }
		}
		if(EmulatorConfig.storeExecutionTraceInADynamicTraceFile)
		{
			try
			{
				StringBuilder tracefilename = new StringBuilder();
				tracefilename.append(SimulationConfig.outputFileName);
				tracefilename.append("_dynamictrace.txt");
				
				fw = new FileWriter(tracefilename.toString());
			}
			catch (IOException e) {
	            e.printStackTrace();
            	misc.Error.showErrorAndExit(e.getMessage());
	        }
		}
		
		numInstructionsCommittedInLastEpoch = 0;
		timeOfLastEpochCounterReset = 0;
		
		numberOfOccurrencesOfLoad = new HashMap<Long, Long>();
		numberOfOccurrencesOfLoadMissingLLC = new HashMap<Long, Long>();
		numberOfOccurrencesOfControl = new HashMap<Long, Long>();
		numberOfOccurrencesOfControlMispredicted = new HashMap<Long, Long>();
		isExpensiveInstruction = new HashMap<Long, Boolean>();
	}
	
	//creates a  new ROB entry, initialises it, and returns it
	//check if there is space in ROB before calling this function
	public ReorderBufferEntry addInstructionToROB(Instruction newInstruction, int threadID)
	{
		if(isFull())
			{
			ReorderBufferEntry first = ROB[head];
			Instruction firstInstruction = first.getInstruction();
			OperationType firstOpType = firstInstruction.getOperationType();								
			long pc = first.getInstruction().getCISCProgramCounter();
			long snum = first.getInstruction().getSerialNo();
			System.out.println(pc +"\t"+snum +"\t"+firstOpType);
			}
		if(!isFull())
		{
			tail = (tail + 1)%MaxROBSize;
			if(head == -1)
			{
				head = 0;
			}
			ReorderBufferEntry newReorderBufferEntry = ROB[tail];
			
			if(newReorderBufferEntry.isValid() == true)
			{
				System.out.println("new rob entry is alread valid");
			}
			
			newReorderBufferEntry.setInstruction(newInstruction);
			newReorderBufferEntry.setThreadID(threadID);
			newReorderBufferEntry.setOperand1PhyReg1(-1);
			newReorderBufferEntry.setOperand1PhyReg2(-1);
			newReorderBufferEntry.setOperand2PhyReg1(-1);
			newReorderBufferEntry.setOperand2PhyReg2(-1);
			newReorderBufferEntry.setPhysicalDestinationRegister(-1);
			newReorderBufferEntry.setRenameDone(false);
			newReorderBufferEntry.setOperand11Available(false);
			newReorderBufferEntry.setOperand12Available(false);
			newReorderBufferEntry.setOperand1Available(false);
			newReorderBufferEntry.setOperand21Available(false);
			newReorderBufferEntry.setOperand22Available(false);
			newReorderBufferEntry.setOperand2Available(false);
			newReorderBufferEntry.setIssued(false);
			newReorderBufferEntry.decodeTime = GlobalClock.getCurrentTime();
			newReorderBufferEntry.IWAddTime = -1;
			newReorderBufferEntry.issueToL1Time = -1;
			newReorderBufferEntry.operandAvailableTime = -1;
			newReorderBufferEntry.issueTime = -1;
			newReorderBufferEntry.executionCompleteTime = -1;
			newReorderBufferEntry.commitTime = -1;
			newReorderBufferEntry.setFUInstance(-1);
			newReorderBufferEntry.setExecuted(false);
			newReorderBufferEntry.setWriteBackDone1(false);
			newReorderBufferEntry.setWriteBackDone2(false);
			newReorderBufferEntry.setAssociatedIWEntry(null);
			newReorderBufferEntry.receivedValueThroughLSQForward = false;
			newReorderBufferEntry.cacheLevelAtWhichLoadHit = -1;
			newReorderBufferEntry.Tune2001_mark = false;
			newReorderBufferEntry.isCriticalByExpense = false;
			newReorderBufferEntry.isLoadThatCausedROBStall = false;
			
			newReorderBufferEntry.setValid(true);
			
			incrementNumAccesses(1);
			
			return newReorderBufferEntry;
		}
		
		return null;
	}
	
	public void performCommits()
	{	
		if(execEngine.isToStall1())
		{
			stall1Count++;
		}
		if(execEngine.isToStall2())
		{
			stall2Count++;
		}
		if(execEngine.isToStall3())
		{
			stall3Count++;
		}
		if(execEngine.isToStall4())
		{
			stall4Count++;
		}
//		if(execEngine.isToStall5())
//		{
//			stall5Count++;
//		}
		if(execEngine.isToStall6())
		{
			stall6Count++;
		}
		
//		if(execEngine.isToStall5() == true /*pipeline stalled due to branch mis-prediction*/)
//		{
//			return;
//		}
		
		boolean anyMispredictedBranch = false;
		headIndexAtExecutionTime = -1;
		tailIndexAtExecutionTime = -1;
		CurrentBranchIndex = -1;
		
		if(config.CoreConfig.graphModel == GraphModel.Tune_2001_3)
		{
			if(head != -1)
				ROB[head].Tune2001_mark = true;
		}
		
		for(int no_insts = 0; no_insts < retireWidth; no_insts++)
		{
			if(head == -1)
			{
				//ROB empty .. does not mean execution has completed
				return;
			}
			
			ReorderBufferEntry first = ROB[head];
			Instruction firstInstruction = first.getInstruction();
			OperationType firstOpType = firstInstruction.getOperationType();								
			long pc = first.getInstruction().getCISCProgramCounter();
			long snum = first.getInstruction().getSerialNo();
			
			if(first.isWriteBackDone() == true)
			{
				//has a thread finished?
				if(firstOpType==OperationType.inValid)
				{
					this.core.currentThreads--;
					
					if(this.core.currentThreads < 0)
					{
						this.core.currentThreads=0;
						System.out.println("num threads < 0");
					}
					
					if(this.core.currentThreads == 0)
					{   //set exec complete only if there are no other thread already 
														  //assigned to this pipeline	
						execEngine.setExecutionComplete(true);
					}
					
					// if(SimulationConfig.pinpointsSimulation == false)
					//{
						setTimingStatistics();
						setPerCoreMemorySystemStatistics();
					//}
					//else
					//{
					//	PinPointsProcessing.processEndOfSlice();
					//}
				}
				
				//if store, and if store not yet validated
				if(firstOpType == OperationType.store && !first.getLsqEntry().isValid())
				{
					break;
				}
				
				//update last valid IP seen
				if(firstInstruction.getCISCProgramCounter() != -1)
				{
					lastValidIPSeen = firstInstruction.getCISCProgramCounter();
				}
				
				if(ROB[(head+1)%MaxROBSize].getInstruction() != null
						&& ROB[(head+1)%MaxROBSize].getInstruction().getCISCProgramCounter() == -1)
				{
					ROB[(head+1)%MaxROBSize].getInstruction().setCISCProgramCounter(firstInstruction.getCISCProgramCounter());
				}
				
				//branch prediction
//				first.isMispredictedBranch = false;
//				if(firstOpType == OperationType.branch)
//				{
//					//perform prediction
//					boolean prediction;
//					prediction = execEngine.getBranchPredictor().predict(
//							lastValidIPSeen,
//							first.getInstruction().isBranchTaken());
//					
//					if(prediction != first.getInstruction().isBranchTaken())
//					{
//						if(SimulationConfig.debugMode)
//						{
//							System.out.println("branch mispredicted : " + firstInstruction.getSerialNo());
//						}
//						
//						anyMispredictedBranch = true;
//						mispredCount++;
//						first.isMispredictedBranch = true;
//						
//						CurrentBranchIndex = head;
//						headIndexAtExecutionTime = first.getHeadPosition();
//						tailIndexAtExecutionTime = first.getTailPosition();
//						//System.out.println("inside commits"+"\t"+first.getInstruction().getSerialNo()+"\t"+first.getInstruction().getOperationType()+"\t"+CurrentBranchIndex+"\t"+headIndexAtExecutionTime);
//						//System.out.println(CurrentBranchIndex+"\t"+headIndexAtExecutionTime);
//						
//						if(config.CoreConfig.graphModel == GraphModel.Srikanth_3Criteria)
//						{
//							RenameLogic.updateBranch(pc, prediction);
//						}
//					}	
//					this.execEngine.getBranchPredictor().incrementNumAccesses(1);
//					
//					//train predictor
//					if(core.getCoreConfig().branchPredictor.predictorMode != BP.TAGE_SC_L)
//					{
//						execEngine.getBranchPredictor().Train(
//								lastValidIPSeen,
//								firstInstruction.isBranchTaken(),
//								prediction
//								);
//					}
//					else
//					{
//						((TAGESCL)execEngine.getBranchPredictor()).Train(
//								lastValidIPSeen,
//								9, //OPTYPE_JMP_DIRECT_COND,
//								firstInstruction.isBranchTaken(),
//								prediction,
//								firstInstruction.getBranchTargetAddress()
//								);
//					}
//					
//					this.execEngine.getBTB().GHRTrain(firstInstruction.isBranchTaken());
//					this.execEngine.getBranchPredictor().incrementNumAccesses(2);
//					
//					branchCount++;
//				}
//				
//				//jump operation
//				if(firstOpType == OperationType.jump)
//				{
//					long actualTarget = first.getInstruction().getBranchTargetAddress();					
//					long predictedTarget = this.execEngine.getBTB().BTBPredict(lastValidIPSeen);
//					
//					if(actualTarget != predictedTarget)
//					{
//						if(SimulationConfig.debugMode)
//						{
//							System.out.println("jump target mispredicted : " + firstInstruction.getSerialNo());
//						}
//						
//						anyMispredictedBranch = true;
//						targetMispredCount++;
//						first.isMispredictedBranch = true;
//						
//						CurrentBranchIndex = head;
//						headIndexAtExecutionTime = first.getHeadPosition();
//						tailIndexAtExecutionTime = first.getTailPosition();
//					}
//					
//					this.execEngine.getBTB().BTBTrain(lastValidIPSeen, actualTarget);
//					
//					if(core.getCoreConfig().branchPredictor.predictorMode == BP.TAGE_SC_L)
//					{
//						((TAGESCL)execEngine.getBranchPredictor()).Train(
//								lastValidIPSeen,
//								4, //OPTYPE_JMP_DIRECT_UNCOND,
//								true,
//								true,
//								firstInstruction.getBranchTargetAddress()
//								);
//					}
//					jumpCount++;
//				}
//				
//				//predicate prediction
//				first.isMispredictedPredicate = false;
//				if(firstInstruction.isPredicate())
//				{
//					//perform prediction
//					boolean prediction = execEngine.getBranchPredictor().predict(
//																		lastValidIPSeen,
//																		!first.getInstruction().isPredicateAndNotExecuted());
//					if(prediction != !first.getInstruction().isPredicateAndNotExecuted())
//					{	
//						if(SimulationConfig.debugMode)
//						{
//							System.out.println("predicate mispredicted : " + firstInstruction.getSerialNo());
//						}
//						
//						anyMispredictedBranch = true;
//						predicateMispredCount++;
//						
//					}
//					
//					//train predictor
//					if(core.getCoreConfig().branchPredictor.predictorMode != BP.TAGE_SC_L)
//					{
//						execEngine.getBranchPredictor().Train(
//								lastValidIPSeen,
//								!firstInstruction.isPredicateAndNotExecuted(),
//								prediction
//								);
//					}
//					else
//					{
//						((TAGESCL)execEngine.getBranchPredictor()).Train(
//								lastValidIPSeen,
//								9, //OPTYPE_JMP_DIRECT_COND,
//								!firstInstruction.isPredicateAndNotExecuted(),
//								prediction,
//								firstInstruction.getBranchTargetAddress()
//								);
//					}
//					predicateCount++;
//				}
				
				first.isMispredictedBranch = firstInstruction.isMispredictedBranch;
				first.isMispredictedPredicate = firstInstruction.isMispredictedPredicate;
				if(firstOpType == OperationType.branch)
				{
					if(firstInstruction.isMispredictedBranch)
					{
						if(config.CoreConfig.graphModel == GraphModel.Srikanth_3Criteria)
						{
							RenameLogic.updateBranch(pc, !firstInstruction.isBranchTaken());
						}
					}
				}
				
				//Signal LSQ for committing the Instruction at the queue head
				if(firstOpType == OperationType.load || firstOpType == OperationType.store)
				{
					if (!first.getLsqEntry().isValid())
					{
						misc.Error.showErrorAndExit("The committed entry is not valid");
					}
					
					execEngine.getCoreMemorySystem().issueLSQCommit(first);
				}
				
				if(firstInstruction.getOperationType() == OperationType.cpuid)
				{
					decrementNumCPUIDsInBuffer();
				}
				
				if(firstInstruction.getOperationType() == OperationType.mfence)
				{
					decrementNumMFencesInBuffer();
				}
				
				if(firstInstruction.getOperationType() == OperationType.sfence)
				{
					decrementNumSFencesInBuffer();
				}
				
				if(firstInstruction.getOperationType() == OperationType.lfence)
				{
					decrementNumLFencesInBuffer();
				}
				
				if(EmulatorConfig.storeExecutionTraceInAFile == true)
				{
					writeInstructionToFile(firstInstruction);
				}
				
				if(EmulatorConfig.storeExecutionTraceInADynamicTraceFile)
				{
					writeInstructionToDynamicTraceFile(firstInstruction, first.isMispredictedBranch, first.isMispredictedPredicate);
				}
				
				if(firstInstruction.getCISCProgramCounter() == -1)
					firstInstruction.setCISCProgramCounter(lastValidIPSeen);
				first.commitTime = GlobalClock.getCurrentTime();
				
				if(config.CoreConfig.ToCompute == true) 
				{
					//criticality training
					//if(execEngine.criticalitySubsystem.graph.isWindowFull())
					switch(config.CoreConfig.graphModel)
					{
						case Fields:
							
						case DDG_NP:
						case DDG_PBP:
						case DDG_RBP:
						case DDG_MemModel_NP:
						case DDG_MemModel_PBP:
						case DDG_MemModel_RBP:
						case DDG_CacheModel_NP:
						case DDG_CacheModel_PBP:
						case DDG_CacheModel_RBP:
						case DDG_MemModel_CacheModel_NP:
						case DDG_MemModel_CacheModel_PBP:
						case DDG_MemModel_CacheModel_RBP:
							
						case base_RISC_NP:
						case base_RISC_PBP:
						case base_RISC_RBP:
						case base_RISC_MemModel_NP:
						case base_RISC_MemModel_PBP:
						case base_RISC_MemModel_RBP:
						case base_RISC_CacheModel_NP:
						case base_RISC_CacheModel_PBP:
						case base_RISC_CacheModel_RBP:
						case base_RISC_MemModel_CacheModel_NP:
						case base_RISC_MemModel_CacheModel_PBP:
						case base_RISC_MemModel_CacheModel_RBP:
							
						case FU_NP:
						case FU_PBP:
						case FU_RBP:
						case FU_MemModel_NP:
						case FU_MemModel_PBP:
						case FU_MemModel_RBP:
						case FU_CacheModel_NP:
						case FU_CacheModel_PBP:
						case FU_CacheModel_RBP:
						case FU_MemModel_CacheModel_NP:
						case FU_MemModel_CacheModel_PBP:
						case FU_MemModel_CacheModel_RBP:
						
						{
							if(execEngine.criticalitySubsystem.graph.isWindowFull()  )
							{
								
								execEngine.criticalitySubsystem.graph.computeEdges();
								execEngine.criticalitySubsystem.graph.computeCriticality();
								//execEngine.criticalitySubsystem.graph.printWindow();
								execEngine.criticalitySubsystem.train();
								execEngine.criticalitySubsystem.graph.slideWindow();
							}
						}
						case Eric_ALOLD:
						case Eric_QOLD:
						case Simanthika_directConsumers:
						{
							if(execEngine.criticalitySubsystem.graph.isWindowFull()  )
							{
								execEngine.criticalitySubsystem.graph.computeCriticality();
								execEngine.criticalitySubsystem.train();
								execEngine.criticalitySubsystem.graph.slideWindow();
							}
						}
						
						default: break;
					}
					
					//execEngine.criticalitySubsystem.graph.insert(first);
					if (config.CoreConfig.graphModel==GraphModel.Fields ||
							config.CoreConfig.graphModel==GraphModel.DDG_NP||config.CoreConfig.graphModel==GraphModel.DDG_PBP ||config.CoreConfig.graphModel==GraphModel.DDG_RBP||
							config.CoreConfig.graphModel==GraphModel.DDG_MemModel_NP ||config.CoreConfig.graphModel==GraphModel.DDG_MemModel_PBP || config.CoreConfig.graphModel==GraphModel.DDG_MemModel_RBP ||
							config.CoreConfig.graphModel==GraphModel.DDG_CacheModel_NP ||config.CoreConfig.graphModel==GraphModel.DDG_CacheModel_PBP || config.CoreConfig.graphModel==GraphModel.DDG_CacheModel_RBP ||
							config.CoreConfig.graphModel==GraphModel.DDG_MemModel_CacheModel_NP ||config.CoreConfig.graphModel==GraphModel.DDG_MemModel_CacheModel_PBP ||config.CoreConfig.graphModel==GraphModel.DDG_MemModel_CacheModel_RBP ||
							config.CoreConfig.graphModel==GraphModel.base_RISC_NP || config.CoreConfig.graphModel==GraphModel.base_RISC_PBP || config.CoreConfig.graphModel==GraphModel.base_RISC_RBP ||
							config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_NP || config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_PBP || config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_RBP ||
							config.CoreConfig.graphModel==GraphModel.base_RISC_CacheModel_NP || config.CoreConfig.graphModel==GraphModel.base_RISC_CacheModel_PBP || config.CoreConfig.graphModel==GraphModel.base_RISC_CacheModel_RBP ||
							config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_CacheModel_NP || config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_CacheModel_PBP ||config.CoreConfig.graphModel==GraphModel.base_RISC_MemModel_CacheModel_RBP || 		
							config.CoreConfig.graphModel==GraphModel.FU_NP ||	config.CoreConfig.graphModel==GraphModel.FU_PBP ||config.CoreConfig.graphModel==GraphModel.FU_RBP ||	
							config.CoreConfig.graphModel==GraphModel.FU_MemModel_NP ||config.CoreConfig.graphModel==GraphModel.FU_MemModel_PBP ||config.CoreConfig.graphModel==GraphModel.FU_MemModel_RBP ||					
							config.CoreConfig.graphModel==GraphModel.FU_CacheModel_NP ||config.CoreConfig.graphModel==GraphModel.FU_CacheModel_PBP ||config.CoreConfig.graphModel==GraphModel.FU_CacheModel_RBP 	||				
							config.CoreConfig.graphModel==GraphModel.FU_MemModel_CacheModel_NP ||config.CoreConfig.graphModel==GraphModel.FU_MemModel_CacheModel_PBP ||config.CoreConfig.graphModel==GraphModel.FU_MemModel_CacheModel_RBP 	||				
							
							config.CoreConfig.graphModel==GraphModel.Eric_QOLD ||config.CoreConfig.graphModel==GraphModel.Eric_ALOLD 
							|| config.CoreConfig.graphModel == GraphModel.Simanthika_directConsumers)
					{
						execEngine.criticalitySubsystem.graph.insert(first);
					}		
					
					if (config.CoreConfig.graphModel == GraphModel.Srinivasan_1998_2
							|| config.CoreConfig.graphModel == GraphModel.Srinivasan_1998_3)
					{
						train_Srinivasan1998_2_3(first);
					}		
					
					if (config.CoreConfig.graphModel == GraphModel.Srinivasan_2001)
					{
						train_Srinivasan2001(first);
					}
					
					if (config.CoreConfig.graphModel == GraphModel.Tune_2001_1
							|| config.CoreConfig.graphModel == GraphModel.Tune_2001_2
							|| config.CoreConfig.graphModel == GraphModel.Tune_2001_3
							|| config.CoreConfig.graphModel == GraphModel.Tune_2001_4
							|| config.CoreConfig.graphModel == GraphModel.Tune_2001_5)
					{
						execEngine.criticalitySubsystem.pcPredictorTable.train(first.getInstruction().getCISCProgramCounter(), first.Tune2001_mark);
					}
					
					if (config.CoreConfig.graphModel == GraphModel.Fisk_1999_1)
					{
						if(first.getInstruction().getOperationType() == OperationType.load
								&& (first.cacheLevelAtWhichLoadHit == 6 || first.cacheLevelAtWhichLoadHit == 1))
							execEngine.criticalitySubsystem.pcPredictorTable.train(first.getInstruction().getCISCProgramCounter(), false);
					}
					
					if (config.CoreConfig.graphModel == GraphModel.Fisk_1999_2)
					{
						train_Fisk1999_2(first);
					}
					
					if (config.CoreConfig.graphModel == GraphModel.Samantika_2009)
					{
						if(GlobalClock.getCurrentTime() - (100000 * core.getStepSize()) >= timeOfLastEpochCounterReset)
						{
							timeOfLastEpochCounterReset = GlobalClock.getCurrentTime() - core.getStepSize();
							numInstructionsCommittedInLastEpoch = 0;
						}
						numInstructionsCommittedInLastEpoch++;
						
						train_Samantika2009(first);
					}
					
					if(config.CoreConfig.graphModel == GraphModel.Expense_Ld
							|| config.CoreConfig.graphModel == GraphModel.Expense_Br
							|| config.CoreConfig.graphModel == GraphModel.Expense_Ld_Br
							|| config.CoreConfig.graphModel == GraphModel.Expense_ROB
							|| config.CoreConfig.graphModel == GraphModel.Expense_ROB_Br)
					{
						train_Expense(first);
					}
				}
				
				RenameLogic.deleteEntry( pc,  snum, first);
				//System.out.println(pc +"\t"+snum +"\t"+first.getInstruction().getOperationType()); 
				//free ROB entry
				retireInstructionAtHead();
				
				//increment number of instructions executed
				core.incrementNoOfInstructionsExecuted();
				if(core.getCoreConfig().periodicReset == true
						&& core.getNoOfInstructionsExecuted()%core.getCoreConfig().resetPeriod==0)
					execEngine.criticalitySubsystem.clear(core.getCoreConfig().numEntriesPredictorTable);
								
				if(core.getNoOfInstructionsExecuted()%1000000==0)
				{					
					System.out.println(core.getNoOfInstructionsExecuted()/1000000 + " 1m done on " + core.getCore_number());
				}

				//debug print
				if(SimulationConfig.debugMode)
				{
					System.out.println("committed : " + GlobalClock.getCurrentTime()/core.getStepSize() + " : " + firstInstruction);
//						System.out.println(first.getOperand1PhyReg1()
//								+ " : " + first.getOperand2PhyReg1()
//								+ " : " + first.getPhysicalDestinationRegister());
				}
				
				//return instruction to pool
				returnInstructionToPool(firstInstruction);
			}
			else
			{
				//commits must be in order
				//System.out.println(pc +"\t"+snum +"\t"+first.getInstruction().getOperationType()); 
			if(config.CoreConfig.graphModel==GraphModel.Eric_ALOLD)
				{
					boolean state = first.getExecuted();
					if(state == false)
					{
						first.setCPbit(1);
					}
				}
			
			if(execEngine.isToStall4())
			{
				if(firstInstruction.getOperationType() == OperationType.load)
					first.isLoadThatCausedROBStall = true;
			}
			
				break;
			}
		}
		
//		if(anyMispredictedBranch)
//		{			
//			handleBranchMisprediction();
//		}
	}
	
	void retireInstructionAtHead()
	{
		ROB[head].setValid(false);
		ROB[head].setInstruction(null);
		ROB[head].executionCompleteTime = -1;
		ROB[head].isMispredictedBranch = false;
		ROB[head].isMispredictedPredicate = false;
		ROB[head].IWAddTime = -1;
		ROB[head].issueTime = -1;
		ROB[head].issueToL1Time = -1;
		ROB[head].operandAvailableTime = -1;
		ROB[head].headPosition = -2;
		ROB[head].tailPosition = -2;
		ROB[head].CPbit = 0;
		ROB[head].cacheLevelAtWhichLoadHit = -2;
		ROB[head].hitConvertedDueToOracleExperiment = false;
		if(ROB[head].getLsqEntry() != null)
		{
			ROB[head].getLsqEntry().setRobEntry(null);
			ROB[head].setLsqEntry(null);
		}
		ROB[head].Tune2001_mark = false;
		if(head == tail)
		{
			head = -1;
			tail = -1;
		}
		else
		{
			head = (head+1)%MaxROBSize;
		}
		incrementNumAccesses(1);
	}
	
	void handleBranchMisprediction()
	{
//		float temp;
//		if(headIndexAtExecutionTime>CurrentBranchPosition) 
//		{
//			diff = MaxROBSize - (Math.abs(CurrentBranchPosition - headIndexAtExecutionTime));
//		}
//		else
//		{
//		diff = Math.abs(CurrentBranchPosition - headIndexAtExecutionTime);
//		}
//		//System.out.println("@handle branch mispred"+"\t"+headIndexAtExecutionTime +"\t"+CurrentBranchPosition + "\t"+ diff);
//		//System.out.println(headIndexAtExecutionTime +"\t"+CurrentBranchPosition + "\t"+ diff);
//		if(diff!=0) 
//		{
//			temp = ((float)(MaxROBSize - diff) / (float) ((float)MaxROBSize/2.0));
//		penalty =  temp*core.getBranchMispredictionPenalty();
//		br_penalty = Math.round(penalty);
//	//	System.out.println("branch mis pred"+"\t"+br_penalty+"\t"+temp+"\t"+temp*core.getBranchMispredictionPenalty());
//		}
//		else
//		{
//			br_penalty = core.getBranchMispredictionPenalty();
//			//System.out.println("not branch mis pred"+"\t"+br_penalty);
//		}
		
		if(SimulationConfig.debugMode)
		{
			System.out.println("branch mispredicted");
		}
		
		if(core.getBranchMispredictionPenalty() <= 0)
		{
			//if branch mispredictions have no penalty
			return;
		}
		
		//impose branch mis-prediction penalty
		execEngine.setToStall5(true);

		diff = tailIndexAtExecutionTime - CurrentBranchIndex;
		diff = (diff < 0) ? (diff + MaxROBSize) : diff;
		br_penalty = Math.round(((float)diff) / ((float)MaxROBSize / 2.0) * core.getBranchMispredictionPenalty());
		
		//set-up event that signals end of misprediction penalty period
		core.getEventQueue().addEvent(
				new MispredictionPenaltyCompleteEvent(
						GlobalClock.getCurrentTime() + br_penalty * core.getStepSize(),
						null,
						this,
						RequestType.MISPRED_PENALTY_COMPLETE));
		
	}
	
	@Override
	public void handleEvent(EventQueue eventQ, Event event) {
		
		if(event.getRequestType() == RequestType.MISPRED_PENALTY_COMPLETE)
		{
			completeMispredictionPenalty();
		}
		
	}
	
	void completeMispredictionPenalty()
	{
		execEngine.setToStall5(false);
	}
	
	void returnInstructionToPool(Instruction instruction)
	{
		try {
			CustomObjectPool.getInstructionPool().returnObject(instruction);
		} catch (Exception e) {
			e.printStackTrace();
		}
	}
	
	private void writeInstructionToFile(Instruction instruction) {
        
		try {
		 
            Instruction tmp = instruction;
            bw.write(tmp.getCISCProgramCounter()+" "+tmp.getOperationType());
            if(tmp.getSourceOperand1()!=null) {
                bw.write(" "+tmp.getSourceOperand1()+" "+tmp.getSourceOperand1().getMemoryLocationFirstOperand()+" "+
                tmp.getSourceOperand1().getMemoryLocationSecondOperand());
            }
            else bw.write(" null null null");
            if(tmp.getSourceOperand2()!=null) {
                bw.write(" "+tmp.getSourceOperand2()+" "+tmp.getSourceOperand2().getMemoryLocationFirstOperand()+" "+
                tmp.getSourceOperand2().getMemoryLocationSecondOperand());
            }
            else bw.write(" null null null");
            if(tmp.getDestinationOperand()!=null) {
                bw.write(" "+tmp.getDestinationOperand()+" "+tmp.getDestinationOperand().getMemoryLocationFirstOperand()+" "+
                tmp.getDestinationOperand().getMemoryLocationSecondOperand());
            }
            else bw.write(" null null null");
            bw.write(" "+tmp.getSourceOperand1MemValue()+" "+
            tmp.getSourceOperand2MemValue()+" "+tmp.getDestinationOperandMemValue()+" "+
            tmp.getBranchTargetAddress()+" "+tmp.isBranchTaken()+" "+tmp.getThreadID()+" "+tmp.getSerialNo()+" "+tmp.isPredicate()+" "+tmp.isPredicateAndNotExecuted()+"\n");
        }
		catch(Exception e)
		{
			e.printStackTrace();
        	misc.Error.showErrorAndExit(e.getMessage());
		}        
    }
	
	
private void writeInstructionToDynamicTraceFile(Instruction instruction, boolean isMispredictedBranch, boolean isMisPredictedPredicate) {
        
		try {
		 
            Instruction tmp = instruction;
            fw.write(tmp.getCISCProgramCounter()+" "+tmp.getOperationType());
            if(tmp.getSourceOperand1()!=null) {
                fw.write(" "+tmp.getSourceOperand1()+" "+tmp.getSourceOperand1().getMemoryLocationFirstOperand()+" "+
                tmp.getSourceOperand1().getMemoryLocationSecondOperand());
            }
            else fw.write(" null null null");
            if(tmp.getSourceOperand2()!=null) {
                fw.write(" "+tmp.getSourceOperand2()+" "+tmp.getSourceOperand2().getMemoryLocationFirstOperand()+" "+
                tmp.getSourceOperand2().getMemoryLocationSecondOperand());
            }
            else fw.write(" null null null");
            if(tmp.getDestinationOperand()!=null) {
                fw.write(" "+tmp.getDestinationOperand()+" "+tmp.getDestinationOperand().getMemoryLocationFirstOperand()+" "+
                tmp.getDestinationOperand().getMemoryLocationSecondOperand());
            }
            else fw.write(" null null null");
            fw.write(" "+tmp.getSourceOperand1MemValue()+" "+
            tmp.getSourceOperand2MemValue()+" "+tmp.getDestinationOperandMemValue()+" "+
            tmp.getBranchTargetAddress()+" "+tmp.isBranchTaken()+" "+tmp.getThreadID()+" "+tmp.getSerialNo()+" "+tmp.isPredicate()+" "+tmp.isPredicateAndNotExecuted()+" "+
            isMispredictedBranch+" "+isMisPredictedPredicate+"\n");            
        }
		catch(Exception e)
		{
			e.printStackTrace();
        	misc.Error.showErrorAndExit(e.getMessage());
		}        
    }



	
	//debug helper - print contents of ROB
	public void dump()
	{
		ReorderBufferEntry e;
		
		System.out.println();
		System.out.println();
		System.out.println("----------ROB dump---------");
		
		if(head == -1)
		{
			return;
		}
		
		int i = head;
		while(true)
		{
			e = ROB[i];
			System.out.println(e.getOperand1PhyReg1() + " ; " + e.getOperand1PhyReg2() + " ; "
					+ e.getOperand2PhyReg1() + " ; "+ e.getOperand2PhyReg2() + " ; " + 
					e.getPhysicalDestinationRegister() + " ; " + 
					e.getIssued() + " ; " + 
					e.getFUInstance() + " ; " + e.getExecuted());
			if(e.getAssociatedIWEntry() != null)
			{
				System.out.println(e.isOperand1Available()
						 + " ; " + e.isOperand2Available());
			}
			System.out.println(e.getInstruction().toString());
			
			if(i == tail)
			{
				break;
			}
			i = (i+1)%MaxROBSize;
		}
		System.out.println();
	}
	
	public void setTimingStatistics()
	{
		core.setCoreCyclesTaken(GlobalClock.getCurrentTime());
	}
	
	public void setPerCoreMemorySystemStatistics()
	{
		if(SimulationConfig.collectInsnWorkingSetInfo==true) {
			setInsWorkingSetStats();
		}
		
		if(SimulationConfig.collectDataWorkingSetInfo==true) {
			setDataWorkingSetStats();
		}
		
	}
	
	private void setInsWorkingSetStats() {
		Statistics.setMinInsWorkingSetSize(execEngine.getCoreMemorySystem().getiCache().minWorkingSetSize, 
			core.getCore_number());
		Statistics.setMaxInsWorkingSetSize(execEngine.getCoreMemorySystem().getiCache().maxWorkingSetSize, 
			core.getCore_number());
		Statistics.setTotalInsWorkingSetSize(execEngine.getCoreMemorySystem().getiCache().totalWorkingSetSize, 
			core.getCore_number());
		Statistics.setNumInsWorkingSetNoted(execEngine.getCoreMemorySystem().getiCache().numFlushesInWorkingSet, 
			core.getCore_number());
		Statistics.setNumInsWorkingSetHits(execEngine.getCoreMemorySystem().getiCache().numWorkingSetHits, 
			core.getCore_number());
		Statistics.setNumInsWorkingSetMisses(execEngine.getCoreMemorySystem().getiCache().numWorkingSetMisses, 
			core.getCore_number());
	}
	
	private void setDataWorkingSetStats() {
		Statistics.setMinDataWorkingSetSize(execEngine.getCoreMemorySystem().getL1Cache().minWorkingSetSize, 
			core.getCore_number());
		Statistics.setMaxDataWorkingSetSize(execEngine.getCoreMemorySystem().getL1Cache().maxWorkingSetSize, 
			core.getCore_number());
		Statistics.setTotalDataWorkingSetSize(execEngine.getCoreMemorySystem().getL1Cache().totalWorkingSetSize, 
			core.getCore_number());
		Statistics.setNumDataWorkingSetNoted(execEngine.getCoreMemorySystem().getL1Cache().numFlushesInWorkingSet, 
			core.getCore_number());
		Statistics.setNumDataWorkingSetHits(execEngine.getCoreMemorySystem().getL1Cache().numWorkingSetHits, 
			core.getCore_number());
		Statistics.setNumDataWorkingSetMisses(execEngine.getCoreMemorySystem().getL1Cache().numWorkingSetMisses, 
			core.getCore_number());
	}

	public boolean isFull()
	{
		if((tail - head) == MaxROBSize - 1)
		{
			return true;
		}
		if((tail - head) == -1)
		{
			return true;
		}
		return false;
	}
	
	public ReorderBufferEntry[] getROB()
	{
		return ROB;
	}
	
	public int indexOf(ReorderBufferEntry reorderBufferEntry)
	{
		if(reorderBufferEntry.pos - head >= 0)
		{
			return (reorderBufferEntry.pos - head);
		}
		else
		{
			return (reorderBufferEntry.pos - head + MaxROBSize);
		}
	}
	
	public int getNumCPUIDsInBuffer() {
		return numCPUIDsInBuffer;
	}

	public void incrementNumCPUIDsInBuffer() {
		this.numCPUIDsInBuffer++;
	}

	public void decrementNumCPUIDsInBuffer() {
		this.numCPUIDsInBuffer--;
	}

	public int getNumMFencesInBuffer() {
		return numMFencesInBuffer;
	}

	public void incrementNumMFencesInBuffer() {
		this.numMFencesInBuffer++;
	}

	public void decrementNumMFencesInBuffer() {
		this.numMFencesInBuffer--;
	}

	public int getNumSFencesInBuffer() {
		return numSFencesInBuffer;
	}

	public void incrementNumSFencesInBuffer() {
		this.numSFencesInBuffer++;
	}

	public void decrementNumSFencesInBuffer() {
		this.numSFencesInBuffer--;
	}

	public int getNumLFencesInBuffer() {
		return numLFencesInBuffer;
	}

	public void incrementNumLFencesInBuffer() {
		this.numLFencesInBuffer++;
	}

	public void decrementNumLFencesInBuffer() {
		this.numLFencesInBuffer--;
	}

	public int getMaxROBSize()
	{
		return MaxROBSize;
	}

	public int getStall1Count() {
		return stall1Count;
	}

	public int getStall2Count() {
		return stall2Count;
	}

	public int getStall3Count() {
		return stall3Count;
	}

	public int getStall4Count() {
		return stall4Count;
	}

	public int getStall5Count() {
		return stall5Count;
	}

	public int getStall6Count() {
		return stall6Count;
	}

	public long getBranchCount() {
		return branchCount;
	}

	public long getMispredCount() {
		return mispredCount;
	}
	
	void incrementNumAccesses(int incrementBy)
	{
		numAccesses += incrementBy;
	}
	
	public EnergyConfig calculateAndPrintEnergy(FileWriter outputFileWriter, String componentName) throws IOException
	{
		EnergyConfig power = new EnergyConfig(core.getRobPower(), numAccesses);
		power.printEnergyStats(outputFileWriter, componentName);
		return power;
	}
	public static void writelog(String msg)
	{
		if(ArchitecturalComponent.getCore(0).getCoreConfig().LogMemorySystemFunctioning == true
				&& ArchitecturalComponent.getCore(0).getNoOfInstructionsExecuted() >= 0 && ArchitecturalComponent.getCore(0).getNoOfInstructionsExecuted() <= 100000) {
			try {
				pipeline.outoforder.OutOrderCoreMemorySystem.Cache_LSQ_DetailsLogger.write(msg);
				//System.out.print(msg);
			} catch (IOException e) {
			e.printStackTrace();
			}
		}
		
	}
	
	void train_Srinivasan1998_2_3(ReorderBufferEntry entryBeingCommitted)
	{
		if(entryBeingCommitted.getInstruction().getOperationType() == OperationType.load)
		{
			int graphDepth = computeGraphDepth(entryBeingCommitted, false);
			execEngine.criticalitySubsystem.pcPredictorTable.train(entryBeingCommitted.getInstruction().getCISCProgramCounter(), graphDepth);
		}
	}
	
	void train_Srinivasan2001(ReorderBufferEntry entryBeingCommitted)
	{
		if(entryBeingCommitted.getInstruction().getOperationType() == OperationType.load)
		{
			boolean isCritical = doesDependentGraphContainMispredictedBranchOrLoadThatMissesAtL1(entryBeingCommitted, false);
			if(isCritical == false)
			{
				int numberOfInstructionsIssuedInWindow = 0;
				for(int i = head; ; i = (i+1)%MaxROBSize)
				{
					if(ROB[i].issueTime >= entryBeingCommitted.issueTime && ROB[i].issueTime - entryBeingCommitted.issueTime <= 8 * core.getStepSize())
						numberOfInstructionsIssuedInWindow++;
					
					if(i == tail)
						break;
				}
				if(numberOfInstructionsIssuedInWindow < 16)
					isCritical = true;
			}
			execEngine.criticalitySubsystem.pcPredictorTable.train(entryBeingCommitted.getInstruction().getCISCProgramCounter(), isCritical);
		}
	}
	
	void train_Fisk1999_2(ReorderBufferEntry entryBeingCommitted)
	{
		if(entryBeingCommitted.getInstruction().getOperationType() == OperationType.load)
		{
			if(entryBeingCommitted.cacheLevelAtWhichLoadHit == 6 || entryBeingCommitted.cacheLevelAtWhichLoadHit == 1)
			{
				execEngine.criticalitySubsystem.pcPredictorTable.train(entryBeingCommitted.getInstruction().getCISCProgramCounter(), false);
			}
			else
			{
				long L1MissAtTime = entryBeingCommitted.issueToL1Time + 5 * core.getStepSize(); //5 is the latency of L1
				long executionCompletionAtTime = entryBeingCommitted.executionCompleteTime;
				int instCtr = numDependentInstsAddedToIWInTimeWindow(entryBeingCommitted, L1MissAtTime, executionCompletionAtTime, false) - 1; //-1 required because entryBeingCommitted is also counted in instCtr
				
				if(instCtr >= 1)
					execEngine.criticalitySubsystem.pcPredictorTable.train(entryBeingCommitted.getInstruction().getCISCProgramCounter(), true);
			}
		}
	}
	
	void train_Samantika2009(ReorderBufferEntry entryBeingCommitted)
	{
		if(((float)numInstructionsCommittedInLastEpoch) / (GlobalClock.getCurrentTime() % (core.getStepSize() * 100000)) >= 4.0)
			return;
		
		if(entryBeingCommitted.getInstruction().getOperationType() == OperationType.load)
		{
			execEngine.criticalitySubsystem.pcPredictorTable.train(entryBeingCommitted.getInstruction().getCISCProgramCounter(), numOneHopDependants(entryBeingCommitted));
		}
	}
	
	HashMap<Long, Long> numberOfOccurrencesOfLoad;
	HashMap<Long, Long> numberOfOccurrencesOfLoadMissingLLC;
	HashMap<Long, Long> numberOfOccurrencesOfControl;
	HashMap<Long, Long> numberOfOccurrencesOfControlMispredicted;
	HashMap<Long, Boolean> isExpensiveInstruction;
	
	void incrementHashMap(HashMap<Long, Long> map, long PC)
	{
		if(map.containsKey(PC))
		{
			map.put(PC,
					map.get(PC) + 1);
		}
		else
		{
			map.put(PC, 1l);
		}
	}
	
	void train_Expense(ReorderBufferEntry entryBeingCommitted)
	{
		if(config.CoreConfig.graphModel == GraphModel.Expense_Ld
				|| config.CoreConfig.graphModel == GraphModel.Expense_Ld_Br
				|| config.CoreConfig.graphModel == GraphModel.Expense_ROB
				|| config.CoreConfig.graphModel == GraphModel.Expense_ROB_Br)
		{
			if(entryBeingCommitted.getInstruction().getOperationType() == OperationType.load)
			{
				incrementHashMap(numberOfOccurrencesOfLoad, entryBeingCommitted.getInstruction().getCISCProgramCounter());
			}
		}
		
		if(config.CoreConfig.graphModel == GraphModel.Expense_Br
				|| config.CoreConfig.graphModel == GraphModel.Expense_Ld_Br
				|| config.CoreConfig.graphModel == GraphModel.Expense_ROB_Br)
		{
			if(entryBeingCommitted.getInstruction().getOperationType() == OperationType.branch
					|| entryBeingCommitted.getInstruction().getOperationType() == OperationType.jump)
			{
				incrementHashMap(numberOfOccurrencesOfControl, entryBeingCommitted.getInstruction().getCISCProgramCounter());
			}
		}
		
		if(config.CoreConfig.graphModel == GraphModel.Expense_Ld
				|| config.CoreConfig.graphModel == GraphModel.Expense_Ld_Br)
		{
			if(entryBeingCommitted.getInstruction().getOperationType() == OperationType.load
					&& entryBeingCommitted.cacheLevelAtWhichLoadHit == -1)
			{
				incrementHashMap(numberOfOccurrencesOfLoadMissingLLC, entryBeingCommitted.getInstruction().getCISCProgramCounter());
				double missRatio = ((double)(numberOfOccurrencesOfLoadMissingLLC.get(entryBeingCommitted.getInstruction().getCISCProgramCounter())))/((double)(numberOfOccurrencesOfLoad.get(entryBeingCommitted.getInstruction().getCISCProgramCounter())));
				if(missRatio >= 0.2)
				{
					entryBeingCommitted.isCriticalByExpense = true;
					isExpensiveInstruction.put(entryBeingCommitted.getInstruction().getCISCProgramCounter(), true);
				}
			}
		}
		
		if(config.CoreConfig.graphModel == GraphModel.Expense_Br
				|| config.CoreConfig.graphModel == GraphModel.Expense_Ld_Br
				|| config.CoreConfig.graphModel == GraphModel.Expense_ROB_Br)
		{
			if((entryBeingCommitted.getInstruction().getOperationType() == OperationType.branch
					|| entryBeingCommitted.getInstruction().getOperationType() == OperationType.jump)
					&& entryBeingCommitted.isMispredictedBranch)
			{
				incrementHashMap(numberOfOccurrencesOfControlMispredicted, entryBeingCommitted.getInstruction().getCISCProgramCounter());
				double missRatio = ((double)(numberOfOccurrencesOfControlMispredicted.get(entryBeingCommitted.getInstruction().getCISCProgramCounter())))/((double)(numberOfOccurrencesOfControl.get(entryBeingCommitted.getInstruction().getCISCProgramCounter())));
				if(missRatio >= 0.15)
				{
					entryBeingCommitted.isCriticalByExpense = true;
					isExpensiveInstruction.put(entryBeingCommitted.getInstruction().getCISCProgramCounter(), true);
				}
			}
		}
		
		if(config.CoreConfig.graphModel == GraphModel.Expense_ROB
				|| config.CoreConfig.graphModel == GraphModel.Expense_ROB_Br)
		{
			if(entryBeingCommitted.getInstruction().getOperationType() == OperationType.load
					&& entryBeingCommitted.isLoadThatCausedROBStall == true)
			{
//				incrementHashMap(numberOfOccurrencesOfLoadStallingROB, entryBeingCommitted.getInstruction().getCISCProgramCounter());
//				double missRatio = ((double)(numberOfOccurrencesOfLoadStallingROB.get(entryBeingCommitted.getInstruction().getCISCProgramCounter())))/((double)(numberOfOccurrencesOfLoad.get(entryBeingCommitted.getInstruction().getCISCProgramCounter())));
//				if(missRatio >= 0.2)
					entryBeingCommitted.isCriticalByExpense = true;
					isExpensiveInstruction.put(entryBeingCommitted.getInstruction().getCISCProgramCounter(), true);
			}
		}
		
		execEngine.criticalitySubsystem.pcPredictorTable.train(entryBeingCommitted.getInstruction().getCISCProgramCounter(), entryBeingCommitted.isCriticalByExpense);
		
		if(entryBeingCommitted.isCriticalByExpense == false && isExpensiveInstruction.containsKey(entryBeingCommitted.getInstruction().getCISCProgramCounter()))
			isExpensiveInstruction.remove(entryBeingCommitted.getInstruction().getCISCProgramCounter());
	}
	
	int computeGraphDepth(ReorderBufferEntry rootEntry, boolean isRecursion)
	{
		if(isRecursion == false)
		{
			for(int i = head; ; i = (i + 1)%MaxROBSize)
			{
				ROB[i].visitedDuringRecursiveAnalysisForCriticalityTraining = false;
				if(ROB[i].pos == tail)
				{
					break;
				}
			}
		}
		
		int graphDepth = 0;
	
		if(rootEntry.pos != tail && (rootEntry.getPhysicalDestinationRegister() != -1 || rootEntry.getInstruction().getOperationType() == OperationType.store))
		{
			for(int i = (rootEntry.pos + 1)%MaxROBSize; ; i = (i + 1)%MaxROBSize)
			{
				if(ROB[i].visitedDuringRecursiveAnalysisForCriticalityTraining == false && isEntry1PotentialParentOfEntry2(rootEntry, ROB[i]))
				{
					//System.out.println(rootEntry.getInstruction().getSerialNo()+"\t"+graphDepth +"\t"+head +"\t"+tail+"\t"+rootEntry.pos+"\t"+ROB[i].getInstruction().getSerialNo());
					int i_graphDepth = computeGraphDepth(ROB[i], true);
					graphDepth = (graphDepth >= i_graphDepth)?graphDepth : i_graphDepth;
					
				}
				if(rootEntry.getInstruction().getDestinationOperand() != null
						&& ROB[i].getInstruction().getDestinationOperand() != null
						&& ROB[i].getInstruction().getDestinationOperand().getOperandType() == rootEntry.getInstruction().getDestinationOperand().getOperandType()
						&& ROB[i].getInstruction().getDestinationOperand().getValue() == (int) rootEntry.getInstruction().getDestinationOperand().getValue())
				{
					break;
				}
				if(rootEntry.getInstruction().getOperationType() == OperationType.store
						&& ROB[i].getInstruction().getOperationType() == OperationType.store
						&& rootEntry.getInstruction().getSourceOperand1MemValue() == ROB[i].getInstruction().getSourceOperand1MemValue())
				{
					break;
				}
				if(ROB[i].pos == tail)
				{
					break;
				}
				
			}
		}
		
		if(config.CoreConfig.graphModel == GraphModel.Srinivasan_1998_2)
		{
			long execT = (rootEntry.executionCompleteTime < 0) ? GlobalClock.getCurrentTime() : rootEntry.executionCompleteTime;
			long issueT = (rootEntry.issueTime < 0) ? GlobalClock.getCurrentTime() : rootEntry.issueTime;
			graphDepth = graphDepth + ((int)(execT - issueT));
		}
		else if(config.CoreConfig.graphModel == GraphModel.Srinivasan_1998_3)
			graphDepth = graphDepth + 1;
		
		rootEntry.visitedDuringRecursiveAnalysisForCriticalityTraining = true;
		
		return graphDepth;
	}
	
	boolean doesDependentGraphContainMispredictedBranchOrLoadThatMissesAtL1(ReorderBufferEntry rootEntry, boolean isRecursion)
	{
		if(isRecursion == false)
		{
			for(int i = head; ; i = (i + 1)%MaxROBSize)
			{
				ROB[i].visitedDuringRecursiveAnalysisForCriticalityTraining = false;
				if(ROB[i].pos == tail)
				{
					break;
				}
			}
		}
		
		if(rootEntry.getInstruction().isMispredictedBranch
				|| (rootEntry.getInstruction().getOperationType() == OperationType.load
						&& rootEntry.cacheLevelAtWhichLoadHit != 6
						&& rootEntry.cacheLevelAtWhichLoadHit != 1))
		{	
			rootEntry.visitedDuringRecursiveAnalysisForCriticalityTraining = true;
			return true;
		}
		
		if(rootEntry.pos != tail && (rootEntry.getPhysicalDestinationRegister() != -1 || rootEntry.getInstruction().getOperationType() == OperationType.store))
		{
			for(int i = (rootEntry.pos + 1)%MaxROBSize; ; i = (i + 1)%MaxROBSize)
			{
				if(ROB[i].visitedDuringRecursiveAnalysisForCriticalityTraining == false && isEntry1PotentialParentOfEntry2(rootEntry, ROB[i]))
				{
					boolean i_retval = doesDependentGraphContainMispredictedBranchOrLoadThatMissesAtL1(ROB[i], true);
					if(i_retval)
					{						
						rootEntry.visitedDuringRecursiveAnalysisForCriticalityTraining = true;
						return true;
					}
				}
				if(rootEntry.getInstruction().getDestinationOperand() != null
						&& ROB[i].getInstruction().getDestinationOperand() != null
						&& ROB[i].getInstruction().getDestinationOperand().getOperandType() == rootEntry.getInstruction().getDestinationOperand().getOperandType()
						&& ROB[i].getInstruction().getDestinationOperand().getValue() == (int) rootEntry.getInstruction().getDestinationOperand().getValue())
				{
					break;
				}
				if(rootEntry.getInstruction().getOperationType() == OperationType.store
						&& ROB[i].getInstruction().getOperationType() == OperationType.store
						&& rootEntry.getInstruction().getSourceOperand1MemValue() == ROB[i].getInstruction().getSourceOperand1MemValue())
				{
					break;
				}
				if(ROB[i].pos == tail)
				{
					break;
				}
			}
		}
		
		rootEntry.visitedDuringRecursiveAnalysisForCriticalityTraining = true;		
		return false;
	}
	
	int numDependentInstsAddedToIWInTimeWindow(ReorderBufferEntry source, long startTime, long endTime, boolean isRecursion)
	{
		if(isRecursion == false)
		{
			for(int i = head; ; i = (i + 1)%MaxROBSize)
			{
				ROB[i].visitedDuringRecursiveAnalysisForCriticalityTraining = false;
				if(ROB[i].pos == tail)
				{
					break;
				}
			}
		}
		
		if((source.getInstruction().getDestinationOperand() == null && source.getInstruction().getOperationType() != OperationType.store) || source.pos == tail)
		{
			source.visitedDuringRecursiveAnalysisForCriticalityTraining = true;
			return (1);
		}
		
		int instCtr = 0;
		for(int i = (source.pos + 1)%MaxROBSize; ; i = (i + 1)%MaxROBSize)
		{
			if(ROB[i].IWAddTime >= startTime && ROB[i].IWAddTime <= endTime)
			{
				if(ROB[i].visitedDuringRecursiveAnalysisForCriticalityTraining == false && isEntry1PotentialParentOfEntry2(source, ROB[i]))
				{
					instCtr = instCtr + numDependentInstsAddedToIWInTimeWindow(ROB[i], startTime, endTime, true); //possibility of double counting, if same descendant is reachable by two paths
				}
			}
			if(source.getInstruction().getDestinationOperand() != null
					&& ROB[i].getInstruction().getDestinationOperand() != null
					&& ROB[i].getInstruction().getDestinationOperand().getOperandType() == source.getInstruction().getDestinationOperand().getOperandType()
					&& ROB[i].getInstruction().getDestinationOperand().getValue() == (int) source.getInstruction().getDestinationOperand().getValue())
			{
				break;
			}
			if(source.getInstruction().getOperationType() == OperationType.store
					&& ROB[i].getInstruction().getOperationType() == OperationType.store
					&& source.getInstruction().getSourceOperand1MemValue() == ROB[i].getInstruction().getSourceOperand1MemValue())
			{
				break;
			}
			if(ROB[i].pos == tail)
			{
				break;
			}
		}
		
		source.visitedDuringRecursiveAnalysisForCriticalityTraining = true;		
		return (instCtr + 1);
	}
	
	int numOneHopDependants(ReorderBufferEntry source)
	{
		if((source.getInstruction().getDestinationOperand() == null && source.getInstruction().getOperationType() != OperationType.store) || source.pos == tail)
			return 0;
		
		int instCtr = 0;
		for(int i = (source.pos + 1)%MaxROBSize; ; i = (i + 1)%MaxROBSize)
		{
			if(isEntry1PotentialParentOfEntry2(source, ROB[i]))
			{
					instCtr = instCtr + 1;
			}
			if(source.getInstruction().getDestinationOperand() != null
					&& ROB[i].getInstruction().getDestinationOperand() != null
					&& ROB[i].getInstruction().getDestinationOperand().getOperandType() == source.getInstruction().getDestinationOperand().getOperandType()
					&& ROB[i].getInstruction().getDestinationOperand().getValue() == (int) source.getInstruction().getDestinationOperand().getValue())
			{
				break;
			}
			if(source.getInstruction().getOperationType() == OperationType.store
					&& ROB[i].getInstruction().getOperationType() == OperationType.store
					&& source.getInstruction().getSourceOperand1MemValue() == ROB[i].getInstruction().getSourceOperand1MemValue())
			{
				break;
			}
			if(ROB[i].pos == tail)
			{
				break;
			}
		}
		
		return (instCtr);
	}
	
	public boolean isEntry1PotentialParentOfEntry2(ReorderBufferEntry entry1, ReorderBufferEntry entry2)
	{
		if(entry1.isValid() == false || entry2.isValid() == false)
		{
			misc.Error.showErrorAndExit("parent check on invalid ROB entries");
		}
		if(entry1.pos == tail)
		{
			return false;
		}
		if(entry1.getPhysicalDestinationRegister() == -1 && entry1.getInstruction().getOperationType() != OperationType.store)
		{
			return false;
		}
		if(entry1.getInstruction().getSerialNo() >= entry2.getInstruction().getSerialNo())
			return false;
		
		if(entry1.getInstruction().getOperationType() == OperationType.store)
		{
			if(entry2.getInstruction().getOperationType() == OperationType.load
					&& entry1.getInstruction().getSourceOperand1MemValue() == entry2.getInstruction().getSourceOperand1MemValue())
				return true;
		}
		else if(entry1.getInstruction() != null && entry1.getInstruction().getDestinationOperand() != null)
		{
			OperandType destOpndType = entry1.getInstruction().getDestinationOperand().getOperandType();
			int destOpndValue = (int) entry1.getInstruction().getDestinationOperand().getValue();
		
			if((entry2.getInstruction().getSourceOperand1() != null
					&& entry2.getInstruction().getSourceOperand1().getOperandType() == destOpndType
					&& entry2.getInstruction().getSourceOperand1().getValue() == destOpndValue)
				|| (entry2.getInstruction().getSourceOperand1() != null
						&& entry2.getInstruction().getSourceOperand1().getOperandType() == OperandType.memory
						&& entry2.getInstruction().getSourceOperand1().getMemoryLocationFirstOperand() != null
						&& entry2.getInstruction().getSourceOperand1().getMemoryLocationFirstOperand().getOperandType() == destOpndType
						&& entry2.getInstruction().getSourceOperand1().getMemoryLocationFirstOperand().getValue() == destOpndValue)
				|| (entry2.getInstruction().getSourceOperand1() != null
						&& entry2.getInstruction().getSourceOperand1().getOperandType() == OperandType.memory
						&& entry2.getInstruction().getSourceOperand1().getMemoryLocationSecondOperand() != null
						&& entry2.getInstruction().getSourceOperand1().getMemoryLocationSecondOperand().getOperandType() == destOpndType
						&& entry2.getInstruction().getSourceOperand1().getMemoryLocationSecondOperand().getValue() == destOpndValue)
				|| (entry2.getInstruction().getSourceOperand2() != null
						&& entry2.getInstruction().getSourceOperand2().getOperandType() == destOpndType
						&& entry2.getInstruction().getSourceOperand2().getValue() == destOpndValue)
				|| (entry2.getInstruction().getSourceOperand2() != null
						&& entry2.getInstruction().getSourceOperand2().getOperandType() == OperandType.memory
						&& entry2.getInstruction().getSourceOperand2().getMemoryLocationFirstOperand() != null
						&& entry2.getInstruction().getSourceOperand2().getMemoryLocationFirstOperand().getOperandType() == destOpndType
						&& entry2.getInstruction().getSourceOperand2().getMemoryLocationFirstOperand().getValue() == destOpndValue)
				|| (entry2.getInstruction().getSourceOperand2() != null
						&& entry2.getInstruction().getSourceOperand2().getOperandType() == OperandType.memory
						&& entry2.getInstruction().getSourceOperand2().getMemoryLocationSecondOperand() != null
						&& entry2.getInstruction().getSourceOperand2().getMemoryLocationSecondOperand().getOperandType() == destOpndType
						&& entry2.getInstruction().getSourceOperand2().getMemoryLocationSecondOperand().getValue() == destOpndValue))
			{
				return true;
			}
		}
		
		return false;
	}
}
