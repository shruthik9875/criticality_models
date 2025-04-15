package pipeline.outoforder;

import config.CoreConfig;
import generic.Core;
import generic.Event;
import generic.EventQueue;
import generic.OperationType;
import generic.PortType;
import generic.SimulationElement;
import pipeline.criticality_subsystem.GraphModel;

public class SelectLogic extends SimulationElement {
	
	Core core;
	OutOrderExecutionEngine execEngine;
	InstructionWindow IW;	
	int issueWidth;
	
	public SelectLogic(Core core, OutOrderExecutionEngine execEngine)
	{
		super(PortType.Unlimited, -1, -1, -1, -1);
		this.core = core;
		this.execEngine = execEngine;
		IW = execEngine.getInstructionWindow();
		issueWidth = core.getIssueWidth();
	}
	
	/*
	 * ready instructions' issue are attempted (maximum of 'issueWidth' number of issues)
	 * important - all issues must be attempted first; only then must awakening be done
	 * 		this is because an awakened instruction is a
	 * 		candidate for issue ONLY in the next cycle 
	 */
	public void performSelect()
	{
		ReorderBuffer ROB = execEngine.getReorderBuffer();		
		if(execEngine.isToStall5() == true /*pipeline stalled due to branch mis-prediction*/
				|| ROB.head == -1 /*ROB empty*/)
		{
			return;
		}
		
		if(config.CoreConfig.graphModel == GraphModel.Tune_2001_1
				|| config.CoreConfig.graphModel == GraphModel.Tune_2001_2)
			train_Tune2001_1_2();
		
		execEngine.getExecutionCore().clearPortUsage();
		
		int noIssued = 0;
		int i;
		ReorderBufferEntry ROBEntry;
		
		i = ROB.head;
		do
		{
			ROBEntry = ROB.ROB[i];
			
			if(ROBEntry.getIssued() == false &&
					ROBEntry.getAssociatedIWEntry() != null)
			{
				if(ROBEntry.getAssociatedIWEntry().issueInstruction())
				{
					//if issued
					noIssued++;						
				}
			}
			
			if(noIssued >= issueWidth)
			{
				break;
			}
			
			i = (i+1)%ROB.MaxROBSize;
			
		}while(i != (ROB.tail+1)%ROB.MaxROBSize);
		
		if(config.CoreConfig.graphModel == GraphModel.Fisk_1999_1)
			update_Fisk1999_1_buffer(noIssued);
	}

	@Override
	public void handleEvent(EventQueue eventQ, Event event) {
				
	}
	
	void train_Tune2001_1_2()
	{
		if(CoreConfig.graphModel == GraphModel.Tune_2001_1
				|| CoreConfig.graphModel == GraphModel.Tune_2001_2)
		{
			ReorderBuffer ROB = execEngine.getReorderBuffer();
			int i;
			ReorderBufferEntry ROBEntry;
			
			i = ROB.head;
			do
			{
				ROBEntry = ROB.ROB[i];
				
				if(ROBEntry.getIssued() == false &&
						ROBEntry.getAssociatedIWEntry() != null)
				{
					if(ROBEntry.isOperand1Available() == false || ROBEntry.isOperand2Available() == false)
					{
						if(CoreConfig.graphModel == GraphModel.Tune_2001_1)
						{
							ROBEntry.Tune2001_mark = true;
						}
						else if(CoreConfig.graphModel == GraphModel.Tune_2001_2)
						{
							if(i != ROB.head)
							{
								boolean srcOpnd1Done = true;
								if(ROBEntry.getInstruction().getSourceOperand1() != null
										&& (ROBEntry.getInstruction().getSourceOperand1().isIntegerRegisterOperand() || ROBEntry.getInstruction().getSourceOperand1().isFloatRegisterOperand()))
									srcOpnd1Done = false;
								boolean srcOpnd11Done = true;
								if(ROBEntry.getInstruction().getSourceOperand1() != null
										&& ROBEntry.getInstruction().getSourceOperand1().isMemoryOperand()
										&& ROBEntry.getInstruction().getSourceOperand1().getMemoryLocationFirstOperand() != null
										&& (ROBEntry.getInstruction().getSourceOperand1().getMemoryLocationFirstOperand().isIntegerRegisterOperand() || ROBEntry.getInstruction().getSourceOperand1().getMemoryLocationFirstOperand().isFloatRegisterOperand()))
									srcOpnd11Done = false;
								boolean srcOpnd12Done = true;
								if(ROBEntry.getInstruction().getSourceOperand1() != null
										&& ROBEntry.getInstruction().getSourceOperand1().isMemoryOperand()
										&& ROBEntry.getInstruction().getSourceOperand1().getMemoryLocationSecondOperand() != null
										&& (ROBEntry.getInstruction().getSourceOperand1().getMemoryLocationSecondOperand().isIntegerRegisterOperand() || ROBEntry.getInstruction().getSourceOperand1().getMemoryLocationSecondOperand().isFloatRegisterOperand()))
									srcOpnd12Done = false;
								boolean srcOpnd2Done = true;
								if(ROBEntry.getInstruction().getSourceOperand2() != null
										&& (ROBEntry.getInstruction().getSourceOperand2().isIntegerRegisterOperand() || ROBEntry.getInstruction().getSourceOperand2().isFloatRegisterOperand()))
									srcOpnd2Done = false;
								boolean srcOpnd21Done = true;
								if(ROBEntry.getInstruction().getSourceOperand2() != null
										&& ROBEntry.getInstruction().getSourceOperand2().isMemoryOperand()
										&& ROBEntry.getInstruction().getSourceOperand2().getMemoryLocationFirstOperand() != null
										&& (ROBEntry.getInstruction().getSourceOperand2().getMemoryLocationFirstOperand().isIntegerRegisterOperand() || ROBEntry.getInstruction().getSourceOperand2().getMemoryLocationFirstOperand().isFloatRegisterOperand()))
									srcOpnd21Done = false;
								boolean srcOpnd22Done = true;
								if(ROBEntry.getInstruction().getSourceOperand2() != null
										&& ROBEntry.getInstruction().getSourceOperand2().isMemoryOperand()
										&& ROBEntry.getInstruction().getSourceOperand2().getMemoryLocationSecondOperand() != null
										&& (ROBEntry.getInstruction().getSourceOperand2().getMemoryLocationSecondOperand().isIntegerRegisterOperand() || ROBEntry.getInstruction().getSourceOperand2().getMemoryLocationSecondOperand().isFloatRegisterOperand()))
									srcOpnd22Done = false;
								boolean memDone = true;
								if(ROBEntry.getInstruction().getOperationType() == OperationType.load)
									memDone = false;
								
								int j = ((i - 1) >= 0)?(i - 1) : (ROB.MaxROBSize - 1);
								do
								{
									if(srcOpnd1Done == false)
									{
										if(ROB.ROB[j].isValid()
												&& ROB.ROB[j].getInstruction() != null
												&& ROB.ROB[j].getInstruction().getDestinationOperand() != null
												&& ROBEntry.getInstruction().getSourceOperand1().getOperandType() == ROB.ROB[j].getInstruction().getDestinationOperand().getOperandType()
												&& ROBEntry.getInstruction().getSourceOperand1().getValue() == ROB.ROB[j].getInstruction().getDestinationOperand().getValue())
										{
											ROB.ROB[j].Tune2001_mark = true;
											srcOpnd1Done = true;
										}
									}
									if(srcOpnd11Done == false)
									{
										if(ROB.ROB[j].isValid()
												&& ROB.ROB[j].getInstruction() != null
												&& ROB.ROB[j].getInstruction().getDestinationOperand() != null
												&& ROBEntry.getInstruction().getSourceOperand1().getMemoryLocationFirstOperand().getOperandType() == ROB.ROB[j].getInstruction().getDestinationOperand().getOperandType()
												&& ROBEntry.getInstruction().getSourceOperand1().getMemoryLocationFirstOperand().getValue() == ROB.ROB[j].getInstruction().getDestinationOperand().getValue())
										{
											ROB.ROB[j].Tune2001_mark = true;
											srcOpnd11Done = true;
										}
									}
									if(srcOpnd12Done == false)
									{
										if(ROB.ROB[j].isValid()
												&& ROB.ROB[j].getInstruction() != null
												&& ROB.ROB[j].getInstruction().getDestinationOperand() != null
												&& ROBEntry.getInstruction().getSourceOperand1().getMemoryLocationSecondOperand().getOperandType() == ROB.ROB[j].getInstruction().getDestinationOperand().getOperandType()
												&& ROBEntry.getInstruction().getSourceOperand1().getMemoryLocationSecondOperand().getValue() == ROB.ROB[j].getInstruction().getDestinationOperand().getValue())
										{
											ROB.ROB[j].Tune2001_mark = true;
											srcOpnd12Done = true;
										}
									}
									if(srcOpnd2Done == false)
									{
										if(ROB.ROB[j].isValid()
												&& ROB.ROB[j].getInstruction() != null
												&& ROB.ROB[j].getInstruction().getDestinationOperand() != null
												&& ROBEntry.getInstruction().getSourceOperand2().getOperandType() == ROB.ROB[j].getInstruction().getDestinationOperand().getOperandType()
												&& ROBEntry.getInstruction().getSourceOperand2().getValue() == ROB.ROB[j].getInstruction().getDestinationOperand().getValue())
										{
											ROB.ROB[j].Tune2001_mark = true;
											srcOpnd2Done = true;
										}
									}
									if(srcOpnd21Done == false)
									{
										if(ROB.ROB[j].isValid()
												&& ROB.ROB[j].getInstruction() != null
												&& ROB.ROB[j].getInstruction().getDestinationOperand() != null
												&& ROBEntry.getInstruction().getSourceOperand2().getMemoryLocationFirstOperand().getOperandType() == ROB.ROB[j].getInstruction().getDestinationOperand().getOperandType()
												&& ROBEntry.getInstruction().getSourceOperand2().getMemoryLocationFirstOperand().getValue() == ROB.ROB[j].getInstruction().getDestinationOperand().getValue())
										{
											ROB.ROB[j].Tune2001_mark = true;
											srcOpnd21Done = true;
										}
									}
									if(srcOpnd22Done == false)
									{
										if(ROB.ROB[j].isValid()
												&& ROB.ROB[j].getInstruction() != null
												&& ROB.ROB[j].getInstruction().getDestinationOperand() != null
												&& ROBEntry.getInstruction().getSourceOperand2().getMemoryLocationSecondOperand().getOperandType() == ROB.ROB[j].getInstruction().getDestinationOperand().getOperandType()
												&& ROBEntry.getInstruction().getSourceOperand2().getMemoryLocationSecondOperand().getValue() == ROB.ROB[j].getInstruction().getDestinationOperand().getValue())
										{
											ROB.ROB[j].Tune2001_mark = true;
											srcOpnd22Done = true;
										}
									}
									if(memDone == false)
									{
										if(ROB.ROB[j].isValid()
												&& ROB.ROB[j].getInstruction() != null
												&& ROB.ROB[j].getInstruction().getOperationType() == OperationType.store
												&& ROBEntry.getInstruction().getSourceOperand1MemValue() == ROB.ROB[j].getInstruction().getSourceOperand1MemValue())
										{
											ROB.ROB[j].Tune2001_mark = true;
											memDone = true;
										}
									}
									if(srcOpnd1Done && srcOpnd11Done && srcOpnd12Done && srcOpnd2Done && srcOpnd21Done && srcOpnd22Done && memDone)
										break;
									if(j == ROB.head)
										break;
									j = ((j - 1) >= 0)?(j - 1) : (ROB.MaxROBSize - 1);
								}while(true);
							}
						}
					}
					break;
				}
				
				i = (i+1)%ROB.MaxROBSize;
				
			}while(i != (ROB.tail+1)%ROB.MaxROBSize);
		}
	}
	
	int Fisk1999_1_buffer;
	void update_Fisk1999_1_buffer(int noIssued)
	{
		Fisk1999_1_buffer = (Fisk1999_1_buffer << 1)%64;
		if(noIssued >= 6)
			Fisk1999_1_buffer++;
	}
	public void train_Fisk1999_1(long PC)
	{
		int numberOf1s = 0;
		int tmp = Fisk1999_1_buffer;
		for(int i = 0; i < 6; i++)
		{
			numberOf1s += (tmp & 1);
			tmp = tmp >> 1;
		}
		
		execEngine.criticalitySubsystem.criticalityPredictorTable.train(PC, (numberOf1s < 3));
	}

}
