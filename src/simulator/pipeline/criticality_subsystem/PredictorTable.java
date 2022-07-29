package pipeline.criticality_subsystem;

import java.util.Random;

public class PredictorTable {

	CounterModel counterModel;
	int table[];
	int numEntries;
	int counterWidth;
	int counterThreshold;
	int maxCounterValue;
	int incrementby;
	int decrementby;
	Random randGenerator;
	
	public PredictorTable(CounterModel counterModel, int numEntries, int counterWidth, int counterThreshold, int incrementby, int decrementby)
	{
		this.counterModel = counterModel;
		if(counterModel == CounterModel.Probabilistic)
			randGenerator = new Random();
		this.numEntries = numEntries;
		this.counterWidth = counterWidth;
		this.counterThreshold = counterThreshold;
		this.maxCounterValue = (int)(Math.pow(2, counterWidth) - 1);
		this.incrementby=incrementby;
		this.decrementby=decrementby;
		table = new int[numEntries];
	}
	
	public int getNumEntries() {
		return numEntries;
	}
	public int getCounterThreshold() {
		return counterThreshold;
	}
	
	public void train(long PC, boolean increment)
	{
		switch(counterModel)
		{
		case Fields :
		{
			if(increment)
			{
				if(table[(int)(PC%numEntries)] < maxCounterValue-incrementby)
//					table[(int)(PC%numEntries)]+=8;
//					replace the 8 with value from config file
					table[(int)(PC%numEntries)]+=incrementby;
				else
					table[(int)(PC%numEntries)] = maxCounterValue;
			}
			else
			{
				if(table[(int)(PC%numEntries)] > 0)
//					table[(int)(PC%numEntries)]--;
					table[(int)(PC%numEntries)]-=decrementby;
			}
			break;
		}
		
		case UpDown :
		{
			if(increment)
			{
				if(table[(int)(PC%numEntries)] < maxCounterValue)
					table[(int)(PC%numEntries)]++;
			}
			else
			{
				if(table[(int)(PC%numEntries)] > 0)
					table[(int)(PC%numEntries)]--;
			}
			break;
		}
		
		case Probabilistic:
		{
			int curCounterValue = table[(int)(PC%numEntries)];
			int rand = randGenerator.nextInt(1000);
			
			if(increment)
			{
				if(curCounterValue < maxCounterValue)
				{
					if(rand < 1000 * (maxCounterValue + 1 - curCounterValue)/(maxCounterValue+2))
						table[(int)(PC%numEntries)]++;
				}
			}
			else
			{
				if(curCounterValue > 0)
				{
					if(rand > 1000 * (maxCounterValue + 1 - curCounterValue)/(maxCounterValue+2))
						table[(int)(PC%numEntries)]--;
				}
			}
			break;
		}
		}
	}
	
	public int predict(long PC)
	{
		switch(counterModel)
		{
		case Fields:
		{
			if(table[(int)(PC%numEntries)] > counterThreshold)
				return 1;
			else
				return 0;
		}
		
		case UpDown:
		{
			if(table[(int)(PC%numEntries)] > counterThreshold)
				return 1;
			else
				return 0;
		}
		
		case Probabilistic:
		{
			return table[(int)(PC%numEntries)];
		}
		}
		
		return -1;
	}
}

