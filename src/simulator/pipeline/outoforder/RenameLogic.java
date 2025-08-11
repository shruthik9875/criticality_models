package pipeline.outoforder;

import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.io.PrintStream;

import config.EnergyConfig;
import config.SimulationConfig;
import generic.Core;
import generic.Event;
import generic.EventQueue;
import generic.GenericCircularQueue;
import generic.GlobalClock;
import generic.Instruction;
import generic.Operand;
import generic.OperandType;
import generic.OperationType;
import generic.PortType;
import generic.SimulationElement;
import config.CoreConfig;
import pipeline.criticality_subsystem.GraphModel;
import pipeline.outoforder.OutOrderExecutionEngine;

public class RenameLogic extends SimulationElement {
	
	Core core;
	OutOrderExecutionEngine execEngine;
	GenericCircularQueue<ReorderBufferEntry> decodeBuffer;
	GenericCircularQueue<ReorderBufferEntry> renameBuffer;
	int renameWidth;
	
	int threadID;
	Instruction instruction;
	ReorderBufferEntry reorderBufferEntry;
	OperationType opType;

	//added for paper models
	static int bufferSize= config.CoreConfig.ROBSize;
	static ArrayList<ReorderBufferEntry> allInstructionsList = new ArrayList<ReorderBufferEntry>();
	private static Map<Long, DependencyTable> dependencyTableHashMap = new HashMap<Long, DependencyTable>(config.CoreConfig.IntRegFileSize);
	static HashMap<Integer, LinkedList<ReorderBufferEntry>> instructionMap = new HashMap<Integer,LinkedList<ReorderBufferEntry>>(config.CoreConfig.IntRegFileSize);	
	int listSize = allInstructionsList.size();
	//public static FileWriter loadDetailsLogger; 
	public long cycleCount =0;	

	public RenameLogic(Core core, OutOrderExecutionEngine execEngine)
	{
		super(PortType.Unlimited, -1, -1 , -1, -1);
		this.core = core;
		this.execEngine = execEngine;
		decodeBuffer = execEngine.getDecodeBuffer();
		renameBuffer = execEngine.getRenameBuffer();
		renameWidth = core.getRenameWidth();
		/*if(config.CoreConfig.LogPerLoadSummaries==true)
		{
			try {
				loadDetailsLogger = new FileWriter(config.CoreConfig.PerLoadSummaryFile);
			} catch (IOException e) {
				e.printStackTrace();
			}
		}*/
	}
	
	public void performRename()
	{
		if(execEngine.isToStall5() == true /*pipeline stalled due to branch mis-prediction*/)
		{
			return;
		}
		
		for(int i = 0; i < renameWidth; i++)
		{
			if(renameBuffer.isFull() == true)
			{
				break;
			}
			
			if(decodeBuffer.peek(0) != null)
			{
				reorderBufferEntry = decodeBuffer.peek(0);
				instruction = reorderBufferEntry.getInstruction();
				threadID = reorderBufferEntry.getThreadID();
				
				//check if the instruction can be assigned a destination register
				if(canDestOperandBeProcessed(reorderBufferEntry))
				{
					//find out which physical registers correspond
					//to the source operands
					processOperand1(reorderBufferEntry);
					processOperand2(reorderBufferEntry);
					
					//check for availability of source operands
					checkOperand1Availability();
					if(reorderBufferEntry.isOperand2Available() == false)
					{
						checkOperand2Availability();
					}
					
					//assign register for destination operand(s)
					processDestOperand(reorderBufferEntry);
					
	//added for calculating dependents
/*if(config.CoreConfig.LogPerLoadSummaries && (reorderBufferEntry.getInstruction().getSerialNo()>1000 && reorderBufferEntry.getInstruction().getSerialNo()<10000 ))
					{
						try {
							
							loadDetailsLogger.write((String.valueOf(reorderBufferEntry.getInstruction().getSerialNo()))+ ",");
							loadDetailsLogger.write((String.valueOf(reorderBufferEntry.getInstruction().getOperationType()))+",");
							loadDetailsLogger.write(String.format("0x%016X", reorderBufferEntry.getInstruction().getCISCProgramCounter()) + ",");
							loadDetailsLogger.write(String.valueOf(reorderBufferEntry.getInstruction().getSourceOperand1()) + ",");
							loadDetailsLogger.write(String.valueOf(reorderBufferEntry.getInstruction().getSourceOperand2()) + ",");
							loadDetailsLogger.write(String.valueOf(reorderBufferEntry.getInstruction().getDestinationOperand()) + ",");
							loadDetailsLogger.write("\n");
						} catch (IOException e) {
							e.printStackTrace();
						}
					}*/
					
					// after renaming, add the instruction to allInstructionsList.
					//adding the ROB entry than instruction as it helps to check registers while looking for dependents.
					
				    allInstructionsList.add(reorderBufferEntry);   
			        long PC = instruction.getCISCProgramCounter();
			        long branchPC = 0;
			       //Creating a hashmap for load and its dependents. 
			        //The key of the hashmap is destination physical register and
			        //value is linked list with load at head and its dependents as following nodes.
			       
			        
			        //case1: if the current instruction whose renaming is completed is a load, 
			        		       
			        LinkedList<ReorderBufferEntry> head = null;
				    if(instruction.getOperationType() == OperationType.load) 
				    {
				    	//Creating an LL for load and adding it to Hashmap
				    	head = new LinkedList<ReorderBufferEntry>();
				    	ReorderBufferEntry loadInstruction = reorderBufferEntry;
				    	
						  head.add(loadInstruction);
						 
						  if (loadInstruction != null) {
							  //making an entry in allInstructionList
							 instructionMap.put(reorderBufferEntry.getPhysicalDestinationRegister(), head);
						  
						  }
				    	int destPhyReg = reorderBufferEntry.getPhysicalDestinationRegister();
				    	int ldSourceOperandPhyReg1 = reorderBufferEntry.getOperand1PhyReg1();
				    	int ldSourceOperandPhyReg2 = reorderBufferEntry.getOperand1PhyReg2();
				    	
				    	// Making entry in dependency Table
				    	 DependencyTable newEntry = new DependencyTable(false, false, destPhyReg, PC, 0, 0, false,false, branchPC);
						 dependencyTableHashMap.put(instruction.getSerialNo(),newEntry);
						    
				    	//check if current load is dependent directly on previous loads.
						 //if so update corresponding load counter and set memory reference flag.
				    	for(DependencyTable item : dependencyTableHashMap.values()) {
							  int destinationPhysicalRegister = item.getDestinationPhysicalRegister();
							  if(ldSourceOperandPhyReg1 == destinationPhysicalRegister ||
							     ldSourceOperandPhyReg2 == destinationPhysicalRegister) {
								  	int currentCounterValue = item.getCounter();
								  	item.setmemFlag(true);
					                item.setCounter(currentCounterValue + 1);
					               
					                if (instructionMap.containsKey(destinationPhysicalRegister)) {
					                	LinkedList<ReorderBufferEntry> existingList = instructionMap.get(destinationPhysicalRegister);
					                	if (existingList != null) {
					                		existingList.add(loadInstruction);
					                		
					                	}
					                	
					                }
    
							  	}
							  }
				    	// traversing back the list to find the dependencies.
				    		int Size = allInstructionsList.size();
				    	    ReorderBufferEntry currentEntry = allInstructionsList.get(Size-1);
				    	    	if(currentEntry != null) {
				    	        	boolean foundLoadWithSameDestination = false;
				    	        	//traversing back and comparing the dependencies 
				    	        	for (int j = Size - 2; j >= 0 && !foundLoadWithSameDestination; j--) {
				    	        		//getting the current instruction from the list.
				    	        		
				    	        		 ReorderBufferEntry previousEntry = allInstructionsList.get(j);
				    	     		 
				    	        		//comparing current instruction to previous instructions till the head of the queue	 
				    	        		if(currentEntry.getOperand1PhyReg1() == previousEntry.getPhysicalDestinationRegister() ||
				    	        				currentEntry.getOperand1PhyReg2() == previousEntry.getPhysicalDestinationRegister() ) {
						    	        		
						    	        			for (Map.Entry<Integer, LinkedList<ReorderBufferEntry>> entry : instructionMap.entrySet()) {
						    	        			    int key = entry.getKey();
						    	        			    LinkedList<ReorderBufferEntry> linkedList = entry.getValue();
						    	        			    for (ReorderBufferEntry node : linkedList) {
						    	        			    	//if previous Instruction is dependent on some other load,
						    	        			    	//we are linking the current node to that particular LL
						    	        			    	if(node.getPhysicalDestinationRegister() == previousEntry.getPhysicalDestinationRegister())
						    	        			    	 linkedList.add(currentEntry);
						    	        			    	 foundLoadWithSameDestination = true;
						    	        			    	 break;
						    	        			    }
						    	        			}
						    	      }
       	
				    	        }
				    	   }
				    } 
				  //case2: if the current instruction whose renaming is completed is a store.
				    //no need to make entries. just check if store is directly dependent on any load.
				   
				    if(reorderBufferEntry.getInstruction().getOperationType() == OperationType.store)
				    { 
				    	ReorderBufferEntry storeInstruction = reorderBufferEntry;
				    	
				    	int phyDestReg = reorderBufferEntry.getPhysicalDestinationRegister();
				    	int sTsourcePhyReg1 = reorderBufferEntry.getOperand1PhyReg1();
				    	int sTsourcePhyReg2 = reorderBufferEntry.getOperand1PhyReg2();
				    	//check if current store is dependent directly on previous loads.
						 //if so update corresponding load counter and set memory reference flag.
				    	for(DependencyTable item : dependencyTableHashMap.values()) {
				    		int destinationPhysicalRegister = item.getDestinationPhysicalRegister();
				    		if(sTsourcePhyReg1 == destinationPhysicalRegister ||
							sTsourcePhyReg2 == destinationPhysicalRegister) {
				    			
				    			int currentCounterValue = item.getCounter();
				    			item.setmemFlag(true);
				    			item.setCounter(currentCounterValue + 1);
				
								  
				    			//Single hop dependent create a node and inserting in to hashmap
				    			if (instructionMap.containsKey(destinationPhysicalRegister)) {
				                	LinkedList<ReorderBufferEntry> existingList = instructionMap.get(destinationPhysicalRegister);
				                	if (existingList != null) {
				                		existingList.add(storeInstruction);
				                		
				                	}
				                	
				                }
				    			
				    		}
				    	}
				    	// traversing back the list to find the dependencies.
				    	int Size = allInstructionsList.size();
			    	    ReorderBufferEntry currentEntry = allInstructionsList.get(Size-1);
			    	    if (currentEntry != null) {
				        	boolean foundLoadWithSameDestination = false;
				    	        	
				    	         	for (int j = Size - 2; j >= 0 && !foundLoadWithSameDestination; j--) {
				    	         		
				    	         		ReorderBufferEntry previousEntry = allInstructionsList.get(j);
				    	         		
				    	         		if(currentEntry.getOperand1PhyReg1() == previousEntry.getPhysicalDestinationRegister() ||
				    	        				currentEntry.getOperand1PhyReg2() == previousEntry.getPhysicalDestinationRegister() ) {
						    	        		
						    	        			
						    	        			for (Map.Entry<Integer, LinkedList<ReorderBufferEntry>> entry : instructionMap.entrySet()) {
						    	        			    int key = entry.getKey();
						    	        			    LinkedList<ReorderBufferEntry> linkedList = entry.getValue();
						    	        			    for (ReorderBufferEntry node : linkedList) {
						    	        			    	//if previous Instruction is dependent on some other load,
						    	        			    	//we are linking the current node to that particular LL
						    	        			    	if(node.getPhysicalDestinationRegister() == previousEntry.getPhysicalDestinationRegister())
						    	        			    	 linkedList.add(storeInstruction);
						    	        			    	 foundLoadWithSameDestination = true;
						    	        			    	 break;
						    	        			    }
						    	        			}
						    	        			
						    	        		
				    	        		 }
			    	        	
				    	        }
				    	        	
				    	        }
					    	
				    }
				  //case3: if the current instruction whose renaming is completed is a branch or a jump.
				    //no need to make entries. just check if branch or jump is directly dependent on any load.
				    if(reorderBufferEntry.getInstruction().getOperationType() == OperationType.branch || 
				       reorderBufferEntry.getInstruction().getOperationType() == OperationType.jump)
				    { 
				    	
				    	ReorderBufferEntry currentEntry = reorderBufferEntry;
				    	branchPC = currentEntry.getInstruction().getCISCProgramCounter();
				    	int branchsourcePhyReg1 = reorderBufferEntry.getOperand1PhyReg1();
				    	int jumpsourcePhyReg1 = reorderBufferEntry.getOperand1PhyReg1();
				    	int destPhyReg = reorderBufferEntry.getPhysicalDestinationRegister();
				    	
				    	//check if current branch or jump is dependent directly on previous loads.
						 //if so update corresponding load counter and set branch flag.
				    	for(DependencyTable item : dependencyTableHashMap.values()) {
				    		int destinationPhysicalRegister = item.getDestinationPhysicalRegister();
				    		if(branchsourcePhyReg1 == destinationPhysicalRegister ||
				    				jumpsourcePhyReg1 == destinationPhysicalRegister ) {
				    			//boolean branchFlag = item.getbranchFlag();
				    			int currentCounterValue = item.getCounter();
				    			item.setbranchFlag(true);
				    			item.setCounter(currentCounterValue + 1);
				    			item.setbranchPC(branchPC);
				   				
				    				if (instructionMap.containsKey(destinationPhysicalRegister)) {
					                	LinkedList<ReorderBufferEntry> existingList = instructionMap.get(destinationPhysicalRegister);
					                	if (existingList != null) {
					                		existingList.add(currentEntry);
					                		
					                	}
					                	
					                }
					    			
				    		}
				    	}
				    			
				    			
				    			// traversing back the list to find the dependencies.
				    			int Size = allInstructionsList.size();
					    	    ReorderBufferEntry entry = allInstructionsList.get(Size-1);
					    	    	if (entry != null) {
						    	        
						    	        	boolean foundLoadWithSameDestination = false;
		
						    	         	for (int j = Size - 2; j >= 0 && !foundLoadWithSameDestination; j--) {
						    	         		
						    	         		ReorderBufferEntry previousEntry = allInstructionsList.get(j);
						    	         		
						    	         		if(currentEntry.getOperand1PhyReg1() == previousEntry.getPhysicalDestinationRegister() ) {
								    	        		
								    	     			for (Map.Entry<Integer, LinkedList<ReorderBufferEntry>> setEntry : instructionMap.entrySet()) {
								    	        			    int key = setEntry.getKey();
								    	        			    LinkedList<ReorderBufferEntry> linkedList = setEntry.getValue();
								    	        			    for (ReorderBufferEntry node : linkedList) {
								    	        			    	//if previous Instruction is dependent on some other load,
								    	        			    	//we are linking the current node to that particular LL
								    	        			    	if(node.getPhysicalDestinationRegister() == previousEntry.getPhysicalDestinationRegister())
								    	        			    	 linkedList.add(entry);
								    	        			    	 foundLoadWithSameDestination = true;
								    	        			    	  break;
								    	        			    }
								    	        			}
								    	        		
						    	        		 }
						 	
						    	        }
				        	
						    	        }
			
			
				    	
				    	
				    }
				  //case4: if the current instruction whose renaming is completed is a non -memory instruction.
				    //no need to make entries. just check if instruction is directly dependent on any load.
				   
				    if(reorderBufferEntry.getInstruction().getOperationType() != OperationType.load &&
				       reorderBufferEntry.getInstruction().getOperationType() != OperationType.store &&
				       reorderBufferEntry.getInstruction().getOperationType() != OperationType.branch && 
					   reorderBufferEntry.getInstruction().getOperationType() != OperationType.jump ){  
				    	ReorderBufferEntry nonLdInstruction = reorderBufferEntry;
				    	
						  int sourceOperandPhyReg1 = reorderBufferEntry.getOperand1PhyReg1();
						  int sourceOperandPhyReg2 = reorderBufferEntry.getOperand2PhyReg1();
						  //int destPhyReg = reorderBufferEntry.getPhysicalDestinationRegister();
						  for(DependencyTable item : dependencyTableHashMap.values()) {
							  int destinationPhysicalRegister = item.getDestinationPhysicalRegister();

							  if(sourceOperandPhyReg1 == destinationPhysicalRegister ||
								 sourceOperandPhyReg2 == destinationPhysicalRegister ) {
						
										int currentCounterValue = item.getCounter();
						                item.setCounter(currentCounterValue + 1);
						                
						    			//Single hop dependent create a node and inserting in to hashmap
						    			if (instructionMap.containsKey(destinationPhysicalRegister)) {
						                	LinkedList<ReorderBufferEntry> existingList = instructionMap.get(destinationPhysicalRegister);
						                	if (existingList != null) {
						                		existingList.add(nonLdInstruction);
						                		
						                	}
						                	
						                } 
						                
						                
									}
							}
						  int Size = allInstructionsList.size();
				    	    ReorderBufferEntry currentEntry = allInstructionsList.get(Size-1);
						    
					    	    
					    	    if (currentEntry != null) {
					    	        
					    	        	boolean foundLoadWithSameDestination = false;
					    	        	for (int j = Size - 2; j >= 0 &&!foundLoadWithSameDestination; j--) {
					    	        		//getting the current instruction from the queue.
					    	        		
					    	        		 ReorderBufferEntry previousEntry = allInstructionsList.get(j);
					    	        		
					    	        		 
					    	        		//comparing current instruction to previous instructions till the head of the queue	 
					    	        		if(currentEntry.getOperand1PhyReg1() == previousEntry.getPhysicalDestinationRegister() ||
					    	        				currentEntry.getOperand2PhyReg1() == previousEntry.getPhysicalDestinationRegister() ) {
							    	 
							    	        			for (Map.Entry<Integer, LinkedList<ReorderBufferEntry>> setEntry : instructionMap.entrySet()) {
							    	        			    int key = setEntry.getKey();
							    	        			    LinkedList<ReorderBufferEntry> linkedList = setEntry.getValue();
							    	        			    for (ReorderBufferEntry node : linkedList) {
							    	        			    	//if previous Instruction is dependent on some other load,
							    	        			    	//we are linking the current node to that particular LL
							    	        			    	//node.getInstruction().getSerialNo();
							    	        			    	if(node.getPhysicalDestinationRegister() == previousEntry.getPhysicalDestinationRegister())
							    	        			    	 linkedList.add(nonLdInstruction);
							    	        			    	foundLoadWithSameDestination = true;
							    	        			    	break;
							    	        			    }
							    	        			}
							    	        		
					    	        		 }
	       	
					    	        }
	    	        	
					    	        }
		    	
					}
					
					if(config.CoreConfig.graphModel == GraphModel.Expense_Ld
							|| config.CoreConfig.graphModel == GraphModel.Expense_Br
							|| config.CoreConfig.graphModel == GraphModel.Expense_Ld_Br
							|| config.CoreConfig.graphModel == GraphModel.Expense_ROB
							|| config.CoreConfig.graphModel == GraphModel.Expense_ROB_Br)
					{
						if(execEngine.getReorderBuffer().isExpensiveInstruction.containsKey(reorderBufferEntry.getInstruction().getCISCProgramCounter()))
						{
							LinkedList<ReorderBufferEntry> ancestors = IBDA(reorderBufferEntry);
							if(ancestors != null)
							{
								for(ReorderBufferEntry robEntry: ancestors)
								{
									robEntry.isCriticalByExpense = true;
								}
							}
						}
					}

					renameBuffer.enqueue(decodeBuffer.dequeue());
					reorderBufferEntry.setRenameDone(true);
					
					execEngine.setToStall2(false);
					
					if(SimulationConfig.debugMode)
					{
						System.out.println("renamed : " + GlobalClock.getCurrentTime()/core.getStepSize() + " : "  + reorderBufferEntry.getInstruction());
					}
				}
				else
				{
					break;
				}
			}
			else
			{
				break;
			}
		}
for (Map.Entry<Integer, LinkedList<ReorderBufferEntry>> entry : instructionMap.entrySet()) {
		    Integer physicalRegister = entry.getKey();
		    LinkedList<ReorderBufferEntry> linkedList = entry.getValue();
		    
		    int linkedListSize = linkedList.size();
		    
		    for (DependencyTable dependecyEntry : dependencyTableHashMap.values()) {
		        if (dependecyEntry.getDestinationPhysicalRegister() == physicalRegister) {
	           
		           dependecyEntry.setmultiHopCounter(linkedListSize);
		           
		            break; // Exit the loop once you find the match
		        }
		    }
  
		}
	}
//table checking code 
	public static boolean LoadCheck(long serialNum, boolean dependecyLoadCheck, boolean consumers_only)
	{
		long directDependants=0;
		long multiHopDependants = 0; 
		boolean memRef=false;
		boolean branchDependant=false;
		boolean loadMiss=false;
		boolean missPredBranch=false; 		
		 DependencyTable item = dependencyTableHashMap.get(serialNum);

		    if (item != null) {
		        int counterValue = item.getCounter();
		        directDependants = counterValue;
		        multiHopDependants = item.getmultiHopCounter();
		        memRef = item.getmemFlag();
		        branchDependant = item.getbranchFlag();
		        loadMiss = item.getloadMiss();
		        missPredBranch = item.getmisPredBranch();
		    }
		    
		    if(dependecyLoadCheck == false && consumers_only == false) 
		    {

		    	if(directDependants > config.CoreConfig.NumOfConsumers||memRef||branchDependant)//Lebeck's model checking direct dependants or laod dependant or branch dependant.
		    	{
		    		return true;
		    	}
		    	else
		    	{

		    		return false;
		    	}
		    }
		    if(dependecyLoadCheck == true && consumers_only == false) 
		    {

		    	if(multiHopDependants > config.CoreConfig.NumOfConsumers||memRef||branchDependant)//Lebeck's model checking multiple dependants or laod dependant or branch dependant.
		    	{
		    		return true;
		    	}
		    	else
		    	{
		    		return false;
		    	}
		    }
		    if(dependecyLoadCheck == false && consumers_only == true) 
		     {

		    	if(directDependants > config.CoreConfig.NumOfConsumers)//Simanthika 's model. checking direct dependants only.
		    	{
		    		return true;
		    	}
		    	else
		    	{

		    		return false;
		    	}
		    }
		    else
		    {
		    	if(loadMiss == true || missPredBranch == true)//Srikanth's model 3 criteria
		    	{
		    		return true;
		    	}
		    	else
		    	{

		    		return false;
		    	}
		    }
			
	}

	public static void updateLoadMiss(long serialNum, boolean status)
	{
	
		 DependencyTable item = dependencyTableHashMap.get(serialNum);

		    if (item != null) {
		    	if(item.getmemFlag()==true) 
		    	{
		        item.setloadMiss(status);
		    	}
		    }
		     
	}
	public static void updateBranch(long branchPC, boolean status)
	{
	
		 DependencyTable item = dependencyTableHashMap.get(branchPC);

		    if (item != null) {
		    	if(item.getbranchFlag()==true) 
		    	{
		        item.setbranchFlag(status);
		       	}
		    }
		     
	}
	public static void  deleteEntry(long pc, long snum, ReorderBufferEntry first)
	{
	
		//once the instructions are committed, remove from allInstrutcions list and 
		//if a load is committed, remove its entry from dependencytable hashmap and instruction map.
		/*for(ReorderBufferEntry entry : allInstructionsList ) {
			if(entry.getInstruction().getSerialNo() == snum) {
				allInstructionsList.remove(entry);
		}*/
		
		/*for(Iterator<ReorderBufferEntry> itr = allInstructionsList.iterator();itr.hasNext();)
			
		{
						
			ReorderBufferEntry entry = itr.next();
			if(entry.getInstruction().getSerialNo()==snum) {
				itr.remove();
			}*/
			
			Iterator<ReorderBufferEntry> iterator = allInstructionsList.iterator();
		    
		    while (iterator.hasNext()) {
		        ReorderBufferEntry entry = iterator.next();
		        if (entry.getInstruction().getSerialNo() == snum) {
		            iterator.remove(); 
		        }
		   // }	
			
			
			
		
		int destPhyReg = first.getPhysicalDestinationRegister(); 
		
		if(first.getInstruction().getOperationType() == OperationType.load) {
			 dependencyTableHashMap.remove(snum);
			 
			if(instructionMap.containsKey(destPhyReg)) {
				//delete the entry 
				instructionMap.remove(destPhyReg);
			}			
		}
		
	}
	}
	//dependency table configuration
	
	 public class DependencyTable {
	    private long serialNumber;
	    private boolean memFlag;
	    private boolean branchFlag;
	    private int destinationPhysicalRegister;
	    private long pc;
	    private int counter;
	    private int multiHopCounter;
	    private boolean loadMiss;
	    private boolean misPredBranch;
	    private long branchPC;

	     DependencyTable(boolean memFlag,boolean branchFlag,  int destinationPhysicalRegister, long pc, int counter, int multiHopCounter, boolean loadMiss, boolean misPredBranch, long branchPC) {
	    	
	    	this.memFlag = memFlag;
	    	this.branchFlag = branchFlag;
	        this.destinationPhysicalRegister = destinationPhysicalRegister;
	        this.pc = pc;
	        this.counter = counter;
	        this.multiHopCounter = multiHopCounter;
	        this.loadMiss = loadMiss;
	        this.misPredBranch = misPredBranch;
	        this.branchPC = branchPC;
	    	}

	    // Getters and setters 
	     public long getSerialNumber() {
	        return serialNumber;
	     }

	    public void setSerialNumber(long serialNumber) {
	        this.serialNumber = serialNumber;
	    	}
	    public boolean getmemFlag() {
	    	return memFlag;
	    }
	    public void setmemFlag(boolean memFlag) {
	    	this.memFlag = memFlag;
	    }
	    public boolean getloadMiss() {
	    	return loadMiss;
	    }
	    public void setloadMiss(boolean loadMiss) {
	    	this.loadMiss = loadMiss;
	    }
	    public boolean getbranchFlag() {
	    	return branchFlag;
	    }
	    public void setbranchFlag(boolean branchFlag) {
	    	this.branchFlag = branchFlag;
	    }
	    public boolean getmisPredBranch() {
	    	return misPredBranch;
	    }
	    public void setmisPredBranch(boolean misPredBranch) {
	    	this.misPredBranch = misPredBranch;
	    }
	      public int getDestinationPhysicalRegister() {
		    return destinationPhysicalRegister;
	      }

	      public void setDestinationPhysicalRegister(int destinationPhysicalRegister) {
			this.destinationPhysicalRegister = destinationPhysicalRegister;
	      }

	      public long getPc() {
	    	  return pc;
	      }

	      public void setPc(long pc) {
		       this.pc = pc;
		    }
	      public long getbranchPC() {
	    	  return branchPC;
	      }

	      public void setbranchPC(long branchPC) {
		       this.branchPC = branchPC;
		    }
	      public int getmultiHopCounter() {
		    return multiHopCounter;
		  }

	      public void setmultiHopCounter(int multiHopCounter) {
		    this.multiHopCounter = multiHopCounter;
		  }
	      
	      public int getCounter() {
			    return counter;
			  }

		  public void setCounter(int counter) {
			  this.counter = counter;
			  }
	}
	/*
	 * find the physical register(s) corresponding to operand 1
	 */
	private void processOperand1(ReorderBufferEntry reorderBufferEntry)
	{
		Operand tempOpnd = reorderBufferEntry.getInstruction().getSourceOperand1();
		if(tempOpnd == null ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.inValid ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.nop ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.cpuid ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.mfence ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.sfence ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.lfence)
		{
			reorderBufferEntry.setOperand1PhyReg1(-1);
			reorderBufferEntry.setOperand1PhyReg2(-1);
			return;
		}

		OperandType tempOpndType = tempOpnd.getOperandType();
		int archReg;
		if(tempOpndType == OperandType.integerRegister)
		{
			archReg = (int) tempOpnd.getValue();
			reorderBufferEntry.setOperand1PhyReg1(execEngine.getIntegerRenameTable().getPhysicalRegister(threadID, archReg));
			reorderBufferEntry.setOperand1PhyReg2(-1);
		}
		else if(tempOpndType == OperandType.vectorRegister)
		{
			archReg = (int) tempOpnd.getValue();
			reorderBufferEntry.setOperand1PhyReg1(execEngine.getVectorRenameTable().getPhysicalRegister(threadID, archReg));
			reorderBufferEntry.setOperand1PhyReg2(-1);
		}
		else if(tempOpndType == OperandType.memory)
		{
			Operand memLocOpnd1 = tempOpnd.getMemoryLocationFirstOperand();
			Operand memLocOpnd2 = tempOpnd.getMemoryLocationSecondOperand();
			
			//processing memoryLocationFirstOperand
			if(memLocOpnd1 == null)
			{
				reorderBufferEntry.setOperand1PhyReg1(-1);
			}
			else
			{
				archReg = (int)memLocOpnd1.getValue();
				tempOpndType = memLocOpnd1.getOperandType();
				
				if(tempOpndType == OperandType.integerRegister)
				{
					reorderBufferEntry.setOperand1PhyReg1(execEngine.getIntegerRenameTable().getPhysicalRegister(threadID, archReg));
				}
				else if(tempOpndType == OperandType.vectorRegister)
				{
					reorderBufferEntry.setOperand1PhyReg1(execEngine.getVectorRenameTable().getPhysicalRegister(threadID, archReg));
				}
				else
				{
					reorderBufferEntry.setOperand1PhyReg1(-1);
				}
			}
			
			//processing memoryLocationSecondOperand
			if(memLocOpnd2 == null)
			{
				reorderBufferEntry.setOperand1PhyReg2(-1);
			}
			else
			{
				archReg = (int)memLocOpnd2.getValue();
				tempOpndType = memLocOpnd2.getOperandType();
				
				if(tempOpndType == OperandType.integerRegister)
				{
					reorderBufferEntry.setOperand1PhyReg2(execEngine.getIntegerRenameTable().getPhysicalRegister(threadID, archReg));
				}
				else if(tempOpndType == OperandType.vectorRegister)
				{
					reorderBufferEntry.setOperand1PhyReg2(execEngine.getVectorRenameTable().getPhysicalRegister(threadID, archReg));
				}
				else
				{
					reorderBufferEntry.setOperand1PhyReg2(-1);
				}
			}
		}
		else
		{
			reorderBufferEntry.setOperand1PhyReg1(-1);
			reorderBufferEntry.setOperand1PhyReg2(-1);
		}
	}
	
	/*
	 * find the physical register(s) corresponding to operand 2
	 */
	private void processOperand2(ReorderBufferEntry reorderBufferEntry)
	{
		Operand tempOpnd = reorderBufferEntry.getInstruction().getSourceOperand2();
		
		if(tempOpnd == null ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.inValid ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.nop ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.cpuid ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.mfence ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.sfence ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.lfence)
		{
			reorderBufferEntry.setOperand2PhyReg1(-1);
			reorderBufferEntry.setOperand2PhyReg2(-1);
			return;
		}

		OperandType tempOpndType = tempOpnd.getOperandType();
		int archReg;
		if(tempOpndType == OperandType.integerRegister)
		{
			archReg = (int) tempOpnd.getValue();
			reorderBufferEntry.setOperand2PhyReg1(execEngine.getIntegerRenameTable().getPhysicalRegister(threadID, archReg));
			reorderBufferEntry.setOperand2PhyReg2(-1);
		}
		else if(tempOpndType == OperandType.vectorRegister)
		{
			archReg = (int) tempOpnd.getValue();
			reorderBufferEntry.setOperand2PhyReg1(execEngine.getVectorRenameTable().getPhysicalRegister(threadID, archReg));
			reorderBufferEntry.setOperand2PhyReg2(-1);
		}
		else if(tempOpndType == OperandType.memory)
		{
			Operand memLocOpnd1 = tempOpnd.getMemoryLocationFirstOperand();
			Operand memLocOpnd2 = tempOpnd.getMemoryLocationSecondOperand();
			
			//processing memoryLocationFirstOperand
			if(memLocOpnd1 == null)
			{
				reorderBufferEntry.setOperand2PhyReg1(-1);
			}
			else
			{
				archReg = (int)memLocOpnd1.getValue();
				tempOpndType = memLocOpnd1.getOperandType();
				
				if(tempOpndType == OperandType.integerRegister)
				{
					reorderBufferEntry.setOperand2PhyReg1(execEngine.getIntegerRenameTable().getPhysicalRegister(threadID, archReg));
				}
				else if(tempOpndType == OperandType.vectorRegister)
				{
					reorderBufferEntry.setOperand2PhyReg1(execEngine.getVectorRenameTable().getPhysicalRegister(threadID, archReg));
				}
				else
				{
					reorderBufferEntry.setOperand2PhyReg1(-1);
				}
			}
			
			//processing memoryLocationSecondOperand
			if(memLocOpnd2 == null)
			{
				reorderBufferEntry.setOperand2PhyReg2(-1);
			}
			else
			{
				archReg = (int)memLocOpnd2.getValue();
				tempOpndType = memLocOpnd2.getOperandType();
				
				if(tempOpndType == OperandType.integerRegister)
				{
					reorderBufferEntry.setOperand2PhyReg2(execEngine.getIntegerRenameTable().getPhysicalRegister(threadID, archReg));
				}
				else if(tempOpndType == OperandType.vectorRegister)
				{
					reorderBufferEntry.setOperand2PhyReg2(execEngine.getVectorRenameTable().getPhysicalRegister(threadID, archReg));
				}
				else
				{
					reorderBufferEntry.setOperand2PhyReg2(-1);
				}
			}
		}
		else
		{
			reorderBufferEntry.setOperand2PhyReg1(-1);
			reorderBufferEntry.setOperand2PhyReg2(-1);
		}
	}
	
	/*
	 * find if registers are available for the destination operand(s)
	 * note : actual allocation isn't done at this point
	 */
	private boolean canDestOperandBeProcessed(ReorderBufferEntry reorderBufferEntry)
	{
		if(reorderBufferEntry.getInstruction().getOperationType() == OperationType.inValid ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.nop ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.cpuid ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.mfence ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.sfence ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.lfence)
		{
			return true;
		}
		
		int numIntRegsRequired = 0;
		int numFloatRegsRequired = 0;
		
		
		Operand tempOpnd = reorderBufferEntry.getInstruction().getDestinationOperand();
		if(tempOpnd != null)
		{
			if(tempOpnd.getOperandType() == OperandType.integerRegister)
			{
				numIntRegsRequired++;
			}
			else if(tempOpnd.getOperandType() == OperandType.vectorRegister)
			{
				numFloatRegsRequired++;
			}
		}
			
		if(numIntRegsRequired <= execEngine.getIntegerRenameTable().getAvailableListSize()
				&& numFloatRegsRequired <= execEngine.getVectorRenameTable().getAvailableListSize())
		{
			return true;
		}
		else
		{
			return false;
		}		
	}
	
	/*
	 * perform renaming to obtain physical register(s) for the destination operand(s)
	 */
	private boolean processDestOperand(ReorderBufferEntry reorderBufferEntry)
	{
		Operand tempOpnd;
		OperandType tempOpndType;
		
		tempOpnd = reorderBufferEntry.getInstruction().getDestinationOperand();
		if(tempOpnd == null ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.inValid ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.nop ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.cpuid ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.mfence ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.sfence ||
				reorderBufferEntry.getInstruction().getOperationType() == OperationType.lfence)
		{
			return true;
		}

		tempOpndType = tempOpnd.getOperandType();
		if(tempOpndType != OperandType.integerRegister &&
				tempOpndType != OperandType.vectorRegister)
		{
			return true;
		}		
		else
		{
			return handleIntFloat(reorderBufferEntry, 1);
		}
	}
	
	boolean handleIntFloat(ReorderBufferEntry reorderBufferEntry, int whichOperand)
	{
		RenameTable tempRN;
		OperandType tempOpndType;
		int registerNumber;
		
		if(whichOperand == 1)
		{
			tempOpndType = reorderBufferEntry.getInstruction().
									getDestinationOperand().getOperandType();
			registerNumber = (int) reorderBufferEntry.getInstruction().getDestinationOperand().getValue();
		}
		else if(whichOperand == 2)
		{
			tempOpndType = reorderBufferEntry.getInstruction().getSourceOperand1().getOperandType();
			registerNumber = (int) reorderBufferEntry.getInstruction().getSourceOperand1().getValue();
		}
		else if(whichOperand == 3)
		{
			tempOpndType = reorderBufferEntry.getInstruction().getSourceOperand2().getOperandType();
			registerNumber = (int) reorderBufferEntry.getInstruction().getSourceOperand2().getValue();
		}
		else
		{
			System.err.println("invalid whichOperand!");
			return true;
		}
		
		if(tempOpndType == OperandType.integerRegister)
		{
			tempRN = execEngine.getIntegerRenameTable();
		}
		else
		{
			tempRN = execEngine.getVectorRenameTable();
		}
		
		int r = tempRN.allocatePhysicalRegister(threadID, registerNumber);
		if(r >= 0)
		{
			//physical register found
			
			if(whichOperand == 1)
			{
				reorderBufferEntry.setPhysicalDestinationRegister(r);
			}
			else if(whichOperand == 2)
			{
				reorderBufferEntry.setOperand1PhyReg1(r);
			}
			else if(whichOperand == 3)
			{
				reorderBufferEntry.setOperand2PhyReg1(r);
			}
			else
			{
				System.err.println("invalid whichOperand!");
				return true;
			}
			tempRN.setValueValid(false, r);
			tempRN.setProducerROBEntry(reorderBufferEntry, r);
			execEngine.setToStall2(false);
			
			return true;
		}
		else
		{
			//look for a physical register in the next clock cycle
			//stall decode because physical register for destination was not allocated
			execEngine.setToStall2(true);
			return false;
		}
	}
	
	void checkOperand1Availability()
	{
		Operand tempOpnd = instruction.getSourceOperand1();
		
		if(tempOpnd == null
				|| reorderBufferEntry.getInstruction().getOperationType() == OperationType.inValid
				|| reorderBufferEntry.getInstruction().getOperationType() == OperationType.nop
				|| reorderBufferEntry.getInstruction().getOperationType() == OperationType.cpuid
				|| reorderBufferEntry.getInstruction().getOperationType() == OperationType.mfence
				|| reorderBufferEntry.getInstruction().getOperationType() == OperationType.sfence
				|| reorderBufferEntry.getInstruction().getOperationType() == OperationType.lfence
				|| tempOpnd.getOperandType() == OperandType.immediate)
		{
			reorderBufferEntry.setOperand1Available(true);
			return;
		}
		
		int tempOpndPhyReg1 = reorderBufferEntry.getOperand1PhyReg1();
		int tempOpndPhyReg2 = reorderBufferEntry.getOperand1PhyReg2();
		boolean[] opndAvailable = OperandAvailabilityChecker.isAvailable(reorderBufferEntry, tempOpnd, tempOpndPhyReg1, tempOpndPhyReg2, core);
		
		OperandType tempOpndType = tempOpnd.getOperandType();
		if(tempOpndType == OperandType.integerRegister ||
				tempOpndType == OperandType.vectorRegister)
		{		
			if(opndAvailable[0] == true)
			{
				reorderBufferEntry.setOperand1Available(true);
			}
		}		
		else if(tempOpndType == OperandType.memory)
		{
			reorderBufferEntry.setOperand11Available(opndAvailable[0]);
			reorderBufferEntry.setOperand12Available(opndAvailable[1]);
			reorderBufferEntry.setOperand1Available(opndAvailable[0] && opndAvailable[1]);
		}
	}
	
	void checkOperand2Availability()
	{
		Operand tempOpnd = reorderBufferEntry.getInstruction().getSourceOperand2();
		
		if(tempOpnd == null
				|| reorderBufferEntry.getInstruction().getOperationType() == OperationType.inValid
				|| reorderBufferEntry.getInstruction().getOperationType() == OperationType.nop
				|| reorderBufferEntry.getInstruction().getOperationType() == OperationType.cpuid
				|| reorderBufferEntry.getInstruction().getOperationType() == OperationType.mfence
				|| reorderBufferEntry.getInstruction().getOperationType() == OperationType.sfence
				|| reorderBufferEntry.getInstruction().getOperationType() == OperationType.lfence
				|| tempOpnd.getOperandType() == OperandType.immediate)
		{
			reorderBufferEntry.setOperand2Available(true);
			return;
		}
		
		int tempOpndPhyReg1 = reorderBufferEntry.getOperand2PhyReg1();
		int tempOpndPhyReg2 = reorderBufferEntry.getOperand2PhyReg2();
		boolean[] opndAvailable = OperandAvailabilityChecker.isAvailable(reorderBufferEntry, tempOpnd, tempOpndPhyReg1, tempOpndPhyReg2, core);
		
		OperandType tempOpndType = tempOpnd.getOperandType();
		if(tempOpndType == OperandType.integerRegister ||
				tempOpndType == OperandType.vectorRegister)
		{
			if(opndAvailable[0] == true)
			{
				reorderBufferEntry.setOperand2Available(true);
			}
		}		
		else if(tempOpndType == OperandType.memory)
		{
			reorderBufferEntry.setOperand21Available(opndAvailable[0]);
			reorderBufferEntry.setOperand22Available(opndAvailable[1]);
			reorderBufferEntry.setOperand2Available(opndAvailable[0] && opndAvailable[1]);
		}
	}

	@Override
	public void handleEvent(EventQueue eventQ, Event event) {
		
	}
	
	public EnergyConfig calculateAndPrintEnergy(FileWriter outputFileWriter, String componentName) throws IOException
	{
		EnergyConfig intRenamePower = execEngine.getIntegerRenameTable().calculateAndPrintEnergy(outputFileWriter, (componentName + ".Int"));
		EnergyConfig floatRenamePower = execEngine.getVectorRenameTable().calculateAndPrintEnergy(outputFileWriter, (componentName + ".Float"));
		
		EnergyConfig totalPower = new EnergyConfig(0, 0);
		totalPower.add(totalPower,  intRenamePower);
		totalPower.add(totalPower,  floatRenamePower);
		
		totalPower.printEnergyStats(outputFileWriter, componentName);
		
		return totalPower;
	}
	
	LinkedList<ReorderBufferEntry> IBDA(ReorderBufferEntry rootEntry)
	{
		ReorderBuffer ROB = execEngine.getReorderBuffer();
		if(rootEntry.pos == ROB.head)
			return null;
		
		boolean intRegsLookingFor[] = new boolean[execEngine.getIntegerRenameTable().nPhyRegisters];
		boolean vecRegsLookingFor[] = new boolean[execEngine.getVectorRenameTable().nPhyRegisters];
		LinkedList<ReorderBufferEntry> ancestors = new LinkedList<ReorderBufferEntry>();

		ReorderBufferEntry[] ROBEntries = ROB.ROB;
		for(int i = rootEntry.pos; ;)
		{
			boolean lookingForArraysToBeUpdated = false;
			if(ROBEntries[i].getInstruction().getDestinationOperand() != null)
			{
				boolean regsLookingFor[] = null;
				int destRegNum = -1;
				if(ROBEntries[i].getInstruction().getDestinationOperand().isIntegerRegisterOperand())
				{
					regsLookingFor = intRegsLookingFor;
					destRegNum = ROBEntries[i].getPhysicalDestinationRegister();
				}
				else if(ROBEntries[i].getInstruction().getDestinationOperand().isFloatRegisterOperand())
				{
					regsLookingFor = vecRegsLookingFor;
					destRegNum = ROBEntries[i].getPhysicalDestinationRegister();
				}
				
				if(regsLookingFor[destRegNum] == true)
				{
					regsLookingFor[destRegNum] = false;
					ancestors.add(ROBEntries[i]);
					lookingForArraysToBeUpdated = true;					
				}
			}
			
			if(lookingForArraysToBeUpdated || i == rootEntry.pos)
			{
				populateLookingForArrays(ROBEntries[i], ROBEntries[i].getInstruction().getSourceOperand1(), ROBEntries[i].getOperand1PhyReg1(), ROBEntries[i].getOperand1PhyReg2(), intRegsLookingFor, vecRegsLookingFor);
				populateLookingForArrays(ROBEntries[i], ROBEntries[i].getInstruction().getSourceOperand2(), ROBEntries[i].getOperand2PhyReg1(), ROBEntries[i].getOperand2PhyReg2(), intRegsLookingFor, vecRegsLookingFor);
			}
			
			if(i == ROB.head)
				break;
			
			i = (i > 0) ? (i-1) : (ROB.MaxROBSize - 1);
		}
		
		return ancestors;
	}
	
	void populateLookingForArrays(ReorderBufferEntry ROBEntry, Operand sourceOperand, int phyReg1, int phyReg2, boolean[] intRegsLookingFor, boolean[] vecRegsLookingFor)
	{
		if(sourceOperand == null)
			return;
		
		if(sourceOperand.isIntegerRegisterOperand())
		{
			intRegsLookingFor[phyReg1] = true;
		}
		if(sourceOperand.isFloatRegisterOperand())
		{
			vecRegsLookingFor[phyReg1] = true;
		}
		if(sourceOperand.isMemoryOperand())
		{
			populateLookingForArrays(ROBEntry, sourceOperand.getMemoryLocationFirstOperand(), phyReg1, -1, intRegsLookingFor, vecRegsLookingFor);
			populateLookingForArrays(ROBEntry, sourceOperand.getMemoryLocationSecondOperand(), phyReg2, -1, intRegsLookingFor, vecRegsLookingFor);
		}
	}

}
