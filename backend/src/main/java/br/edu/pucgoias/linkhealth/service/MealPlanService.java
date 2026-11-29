package br.edu.pucgoias.linkhealth.service;

import br.edu.pucgoias.linkhealth.api.error.InvalidRequestException;
import br.edu.pucgoias.linkhealth.api.error.ResourceNotFoundException;
import br.edu.pucgoias.linkhealth.domain.FollowUpStatus;
import br.edu.pucgoias.linkhealth.domain.MealItem;
import br.edu.pucgoias.linkhealth.domain.MealPlan;
import br.edu.pucgoias.linkhealth.domain.MealPlanRepository;
import br.edu.pucgoias.linkhealth.domain.PlannedMeal;
import java.time.LocalTime;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile({"local", "postgres"})
@Transactional
public class MealPlanService {
    private final MealPlanRepository repository;
    private final FollowUpService followUps;
    private final Clock clock;

    public MealPlanService(MealPlanRepository repository, FollowUpService followUps) {
        this(repository, followUps, Clock.systemUTC());
    }
    @Autowired
    public MealPlanService(MealPlanRepository repository, FollowUpService followUps, Clock clock) {
        this.repository = repository;
        this.followUps = followUps;
        this.clock = clock;
    }

    public MealPlan createDraft(UUID followUpId) {
        requireActiveFollowUp(followUpId);
        return repository.save(new MealPlan(UUID.randomUUID(), followUpId, false, List.of()));
    }

    public List<MealPlan> byFollowUp(UUID followUpId) {
        followUps.find(followUpId);
        return repository.findByFollowUpId(followUpId);
    }

    public MealPlan find(UUID planId) {
        return repository.findById(planId)
                .orElseThrow(() -> new ResourceNotFoundException("Plano alimentar não encontrado."));
    }

    public synchronized MealPlan addMeal(UUID planId, String name, LocalTime time) {
        MealPlan plan = requireDraft(planId);
        List<PlannedMeal> meals = new ArrayList<>(plan.meals());
        meals.add(new PlannedMeal(UUID.randomUUID(), requiredText(name), time, List.of()));
        return saveMeals(plan, meals);
    }

    public synchronized MealPlan updateMeal(UUID planId, UUID mealId, String name, LocalTime time) {
        MealPlan plan = requireDraft(planId);
        PlannedMeal meal = findMeal(plan, mealId);
        return replaceMeal(plan, new PlannedMeal(meal.id(), requiredText(name), time, meal.items(), meal.logicalId()));
    }

    public synchronized MealPlan removeMeal(UUID planId, UUID mealId) {
        MealPlan plan = requireDraft(planId);
        findMeal(plan, mealId);
        return saveMeals(plan, plan.meals().stream().filter(meal -> !meal.id().equals(mealId)).toList());
    }

    public synchronized MealPlan addItem(UUID planId, UUID mealId, String description) {
        MealPlan plan = requireDraft(planId);
        PlannedMeal meal = findMeal(plan, mealId);
        List<MealItem> items = new ArrayList<>(meal.items());
        items.add(new MealItem(UUID.randomUUID(), requiredText(description)));
        return replaceMeal(plan, new PlannedMeal(meal.id(), meal.name(), meal.time(), items, meal.logicalId()));
    }

    public synchronized MealPlan updateItem(UUID planId, UUID mealId, UUID itemId, String description) {
        MealPlan plan = requireDraft(planId);
        PlannedMeal meal = findMeal(plan, mealId);
        findItem(meal, itemId);
        List<MealItem> items = meal.items().stream()
                .map(item -> item.id().equals(itemId) ? new MealItem(itemId, requiredText(description)) : item)
                .toList();
        return replaceMeal(plan, new PlannedMeal(meal.id(), meal.name(), meal.time(), items, meal.logicalId()));
    }

    public synchronized MealPlan removeItem(UUID planId, UUID mealId, UUID itemId) {
        MealPlan plan = requireDraft(planId);
        PlannedMeal meal = findMeal(plan, mealId);
        findItem(meal, itemId);
        List<MealItem> items = meal.items().stream().filter(item -> !item.id().equals(itemId)).toList();
        return replaceMeal(plan, new PlannedMeal(meal.id(), meal.name(), meal.time(), items, meal.logicalId()));
    }

    public synchronized MealPlan activate(UUID planId) {
        MealPlan plan = requireDraft(planId);
        requireActiveFollowUp(plan.followUpId());
        requireCompleteMeals(plan.meals());
        return repository.activate(new MealPlan(plan.id(), plan.followUpId(), true, true, plan.meals(), clock.instant(), null));
    }

    public synchronized void deleteDraft(UUID planId) {
        repository.deleteById(requireDraft(planId).id());
    }

    private MealPlan requireDraft(UUID planId) {
        MealPlan plan = find(planId);
        requireActiveFollowUp(plan.followUpId());
        plan = repository.findFresh(planId).orElseThrow(() -> new ResourceNotFoundException("Plano alimentar não encontrado."));
        if (plan.published()) {
            throw new InvalidRequestException("Este plano faz parte do histórico. Copie como rascunho para alterar.");
        }
        return plan;
    }

    private void requireActiveFollowUp(UUID followUpId) {
        followUps.lockActive(followUpId);
    }

    public synchronized MealPlan copyDraft(UUID planId) {
        MealPlan source = find(planId);
        requireActiveFollowUp(source.followUpId());
        List<PlannedMeal> copied = source.meals().stream()
                .map(m -> new PlannedMeal(UUID.randomUUID(), m.name(), m.time(), m.items().stream()
                        .map(i -> new MealItem(UUID.randomUUID(), i.description())).toList(), m.logicalId())).toList();
        return repository.save(new MealPlan(UUID.randomUUID(), source.followUpId(), false, copied));
    }

    /** Um card e sua publicacao ficam na mesma transacao. Rascunhos parciais nunca chegam ao paciente. */
    public synchronized MealPlan saveMeal(UUID planId, UUID mealId, String name, LocalTime time, List<MealItem> values) {
        MealPlan plan = requireDraft(planId);
        PlannedMeal previous = mealId == null ? null : findMeal(plan, mealId);
        if (values == null || values.isEmpty()) throw new InvalidRequestException("Informe pelo menos um alimento.");
        List<MealItem> items = new ArrayList<>();
        var seen = new java.util.HashSet<UUID>();
        for (MealItem value : values) {
            if (value.id() != null) {
                if (previous == null) throw new InvalidRequestException("Alimento não pertence a esta refeição.");
                findItem(previous, value.id());
                if (!seen.add(value.id())) throw new InvalidRequestException("Alimento duplicado.");
            }
            items.add(new MealItem(value.id() == null ? UUID.randomUUID() : value.id(), requiredText(value.description())));
        }
        UUID id = previous == null ? UUID.randomUUID() : previous.id();
        PlannedMeal saved = new PlannedMeal(id, requiredText(name), time, items, previous == null ? id : previous.logicalId());
        List<PlannedMeal> meals = new ArrayList<>(plan.meals());
        if (previous == null) meals.add(saved);
        else meals.replaceAll(m -> m.id().equals(saved.id()) ? saved : m);
        requireCompleteMeals(meals);
        saveMeals(plan, meals);
        return activate(planId);
    }

    public synchronized MealPlan removeAndPublish(UUID planId, UUID mealId) {
        MealPlan plan = requireDraft(planId);
        findMeal(plan, mealId);
        requireCompleteMeals(plan.meals().stream().filter(m -> !m.id().equals(mealId)).toList());
        removeMeal(planId, mealId);
        return activate(planId);
    }

    private void requireCompleteMeals(List<PlannedMeal> meals) {
        if (meals.stream().anyMatch(meal -> meal.items().isEmpty())) {
            throw new InvalidRequestException("Cada refeição precisa de pelo menos um alimento.");
        }
    }

    private PlannedMeal findMeal(MealPlan plan, UUID mealId) {
        return plan.meals().stream().filter(meal -> meal.id().equals(mealId)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Refeição não encontrada no plano."));
    }

    private MealItem findItem(PlannedMeal meal, UUID itemId) {
        return meal.items().stream().filter(item -> item.id().equals(itemId)).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Item não encontrado na refeição."));
    }

    private MealPlan replaceMeal(MealPlan plan, PlannedMeal replacement) {
        return saveMeals(plan, plan.meals().stream()
                .map(meal -> meal.id().equals(replacement.id()) ? replacement : meal).toList());
    }

    private MealPlan saveMeals(MealPlan plan, List<PlannedMeal> meals) {
        return repository.save(new MealPlan(plan.id(), plan.followUpId(), false, meals));
    }

    private String requiredText(String value) {
        if (value == null || value.isBlank()) {
            throw new InvalidRequestException("O texto não pode estar vazio.");
        }
        return value.trim();
    }
}
